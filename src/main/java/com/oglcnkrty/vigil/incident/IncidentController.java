package com.oglcnkrty.vigil.incident;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.oglcnkrty.vigil.common.CurrentUser;
import com.oglcnkrty.vigil.monitor.Monitor;
import com.oglcnkrty.vigil.monitor.MonitorRepository;
import com.oglcnkrty.vigil.monitor.MonitorService;

import org.springframework.data.domain.Limit;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class IncidentController {

	record IncidentResponse(Long id, Long monitorId, String monitorName, Instant startedAt, Instant resolvedAt,
			Long durationSeconds, String cause) {
	}

	private final IncidentRepository incidents;
	private final MonitorRepository monitors;
	private final MonitorService monitorService;
	private final Clock clock;

	IncidentController(IncidentRepository incidents, MonitorRepository monitors, MonitorService monitorService,
			Clock clock) {
		this.incidents = incidents;
		this.monitors = monitors;
		this.monitorService = monitorService;
		this.clock = clock;
	}

	@GetMapping("/monitors/{id}/incidents")
	@Transactional(readOnly = true)
	List<IncidentResponse> forMonitor(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		Monitor monitor = monitorService.find(CurrentUser.id(jwt), id);
		return incidents.findByMonitorIdOrderByStartedAtDesc(id, Limit.of(50)).stream()
			.map(i -> toResponse(i, monitor.getName()))
			.toList();
	}

	@GetMapping("/incidents")
	@Transactional(readOnly = true)
	List<IncidentResponse> recent(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "30") int days) {
		Map<Long, String> names = monitors.findByOwnerIdOrderByNameAsc(CurrentUser.id(jwt)).stream()
			.collect(Collectors.toMap(Monitor::getId, Monitor::getName, (a, b) -> a));
		if (names.isEmpty()) {
			return List.of();
		}
		Instant since = clock.instant().minus(Duration.ofDays(Math.clamp(days, 1, 90)));
		return incidents.findRecent(names.keySet(), since).stream()
			.map(i -> toResponse(i, names.get(i.getMonitorId())))
			.toList();
	}

	private IncidentResponse toResponse(Incident i, String monitorName) {
		Instant end = i.getResolvedAt() != null ? i.getResolvedAt() : clock.instant();
		return new IncidentResponse(i.getId(), i.getMonitorId(), monitorName, i.getStartedAt(), i.getResolvedAt(),
				Duration.between(i.getStartedAt(), end).toSeconds(), i.getCause());
	}

}
