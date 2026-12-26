package com.oglcnkrty.vigil.check;

import java.sql.Timestamp;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

import com.oglcnkrty.vigil.config.VigilProperties;
import com.oglcnkrty.vigil.monitor.MonitorType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Finds due monitors and runs their checks.
 *
 * <p>Claiming uses {@code SELECT ... FOR UPDATE SKIP LOCKED} and immediately moves
 * {@code next_check_at} forward by one interval, so any number of instances can poll the
 * same table: each due monitor is handed to exactly one of them, without a coordinator
 * or a distributed lock service. Checks then run on virtual threads, outside any
 * transaction, bounded by a semaphore.
 */
@Component
@ConditionalOnProperty(name = "vigil.checks.enabled", havingValue = "true", matchIfMissing = true)
class CheckScheduler {

	private static final Logger log = LoggerFactory.getLogger(CheckScheduler.class);

	private final JdbcTemplate jdbc;
	private final TransactionTemplate tx;
	private final List<MonitorChecker> checkers;
	private final CheckRecorder recorder;
	private final VigilProperties properties;
	private final MeterRegistry meters;
	private final Semaphore permits;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	CheckScheduler(JdbcTemplate jdbc, TransactionTemplate tx, List<MonitorChecker> checkers, CheckRecorder recorder,
			VigilProperties properties, MeterRegistry meters) {
		this.jdbc = jdbc;
		this.tx = tx;
		this.checkers = checkers;
		this.recorder = recorder;
		this.properties = properties;
		this.meters = meters;
		this.permits = new Semaphore(properties.checks().maxConcurrentChecks());
		meters.gauge("vigil.checks.in_flight", permits,
				p -> properties.checks().maxConcurrentChecks() - p.availablePermits());
	}

	@Scheduled(fixedDelayString = "${vigil.checks.poll-interval:1s}")
	void poll() {
		int capacity = Math.min(properties.checks().batchSize(), permits.availablePermits());
		if (capacity == 0) {
			return;
		}
		List<MonitorTarget> due = claim(capacity);
		for (MonitorTarget target : due) {
			permits.acquireUninterruptibly();
			executor.submit(() -> {
				try {
					run(target);
				}
				finally {
					permits.release();
				}
			});
		}
	}

	List<MonitorTarget> claim(int limit) {
		List<MonitorTarget> claimed = tx.execute(status -> jdbc.query("""
				WITH due AS (
				    SELECT id FROM monitors
				    WHERE paused = FALSE AND next_check_at <= now()
				    ORDER BY next_check_at
				    LIMIT ?
				    FOR UPDATE SKIP LOCKED)
				UPDATE monitors m
				SET next_check_at = now() + make_interval(secs => m.interval_seconds)
				FROM due WHERE m.id = due.id
				RETURNING m.id, m.type, m.url, m.http_method, m.expected_status, m.keyword, m.host, m.port,
				          m.interval_seconds, m.timeout_ms, m.last_ping_at""",
				(rs, i) -> {
					Timestamp lastPing = rs.getTimestamp("last_ping_at");
					return new MonitorTarget(rs.getLong("id"), MonitorType.valueOf(rs.getString("type")),
							rs.getString("url"), rs.getString("http_method"), rs.getString("expected_status"),
							rs.getString("keyword"), rs.getString("host"), (Integer) rs.getObject("port"),
							rs.getInt("interval_seconds"), rs.getInt("timeout_ms"),
							lastPing == null ? null : lastPing.toInstant());
				}, limit));
		return claimed == null ? List.of() : claimed;
	}

	private void run(MonitorTarget target) {
		try {
			MonitorChecker checker = checkers.stream().filter(c -> c.supports(target.type())).findFirst()
				.orElseThrow(() -> new IllegalStateException("No checker for " + target.type()));
			CheckOutcome outcome = Timer.builder("vigil.check.duration")
				.tag("type", target.type().name())
				.register(meters)
				.record(() -> checker.check(target));
			recorder.record(target, outcome);
		}
		catch (RuntimeException e) {
			// The next poll will try again; a failure here must not kill the scheduler.
			log.error("Recording check for monitor {} failed", target.id(), e);
		}
	}

	@PreDestroy
	void shutdown() {
		executor.shutdown();
	}
}
