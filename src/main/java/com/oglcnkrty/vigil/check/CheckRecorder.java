package com.oglcnkrty.vigil.check;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.oglcnkrty.vigil.check.MonitorStateMachine.Transition;
import com.oglcnkrty.vigil.incident.Incident;
import com.oglcnkrty.vigil.incident.IncidentRepository;
import com.oglcnkrty.vigil.live.MonitorChangedEvent;
import com.oglcnkrty.vigil.monitor.Monitor;
import com.oglcnkrty.vigil.monitor.MonitorMapper;
import com.oglcnkrty.vigil.monitor.MonitorRepository;
import com.oglcnkrty.vigil.notify.NotificationOutbox;
import com.oglcnkrty.vigil.stats.StatsService;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists one check result and everything that follows from it, atomically:
 * the raw result, the daily rollup, the new monitor state, incidents and alerts.
 * The monitor row is locked first, so results for the same monitor are applied one at
 * a time even across instances.
 */
@Component
class CheckRecorder {

	private final MonitorRepository monitors;
	private final IncidentRepository incidents;
	private final NotificationOutbox outbox;
	private final StatsService stats;
	private final MonitorMapper mapper;
	private final JdbcTemplate jdbc;
	private final ApplicationEventPublisher events;
	private final MeterRegistry meters;
	private final Clock clock;

	CheckRecorder(MonitorRepository monitors, IncidentRepository incidents, NotificationOutbox outbox,
			StatsService stats, MonitorMapper mapper, JdbcTemplate jdbc, ApplicationEventPublisher events,
			MeterRegistry meters, Clock clock) {
		this.monitors = monitors;
		this.incidents = incidents;
		this.outbox = outbox;
		this.stats = stats;
		this.mapper = mapper;
		this.jdbc = jdbc;
		this.events = events;
		this.meters = meters;
		this.clock = clock;
	}

	@Transactional
	public void record(MonitorTarget target, CheckOutcome outcome) {
		Monitor monitor = monitors.findByIdForUpdate(target.id()).orElse(null);
		if (monitor == null || monitor.isPaused()) {
			return; // deleted or paused while the check was running
		}
		Instant now = clock.instant();
		String message = outcome.boundedMessage();

		jdbc.update("""
				INSERT INTO check_results (monitor_id, checked_at, success, response_time_ms, status_code, message)
				VALUES (?, ?, ?, ?, ?, ?)""", monitor.getId(), Timestamp.from(now), outcome.success(),
				outcome.responseTimeMs(), outcome.statusCode(), message);
		stats.recordDaily(monitor.getId(), now, outcome.success(), outcome.responseTimeMs());

		monitor.recordCheck(now, outcome.responseTimeMs(), message, outcome.sslExpiresAt());
		Transition t = MonitorStateMachine.next(monitor.getStatus(), monitor.getConsecutiveFailures(),
				monitor.getFailureThreshold(), outcome.success());
		monitor.applyState(t.status(), t.consecutiveFailures(), now);

		List<Long> channels = List.copyOf(monitor.getChannelIds());
		switch (t.event()) {
			case WENT_DOWN -> {
				incidents.save(new Incident(monitor.getId(), now, message));
				outbox.enqueueDown(monitor.getId(), monitor.getName(), describe(monitor), message, channels);
			}
			case RECOVERED -> {
				Duration downtime = incidents.findByMonitorIdAndResolvedAtIsNull(monitor.getId())
					.map(incident -> incident.resolve(now))
					.orElse(Duration.ZERO);
				outbox.enqueueUp(monitor.getId(), monitor.getName(), describe(monitor), downtime, channels);
			}
			case NONE -> {
			}
		}

		meters.counter("vigil.checks", "type", monitor.getType().name(), "result",
				outcome.success() ? "up" : "down").increment();
		Double uptime24h = stats.uptime24h(List.of(monitor.getId())).get(monitor.getId());
		events.publishEvent(new MonitorChangedEvent(monitor.getOwnerId(), mapper.toResponse(monitor, uptime24h)));
	}

	private static String describe(Monitor m) {
		return switch (m.getType()) {
			case HTTP, KEYWORD -> m.getHttpMethod() + " " + m.getUrl();
			case TCP -> m.getHost() + ":" + m.getPort();
			case HEARTBEAT -> "heartbeat every " + m.getIntervalSeconds() + "s";
		};
	}

}
