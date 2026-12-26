package com.oglcnkrty.vigil.stats;

import java.util.List;

import com.oglcnkrty.vigil.common.CurrentUser;
import com.oglcnkrty.vigil.monitor.MonitorService;
import com.oglcnkrty.vigil.stats.StatsService.CheckRow;
import com.oglcnkrty.vigil.stats.StatsService.DayBar;
import com.oglcnkrty.vigil.stats.StatsService.ResponsePoint;
import com.oglcnkrty.vigil.stats.StatsService.Uptime;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/monitors/{id}")
class StatsController {

	private final StatsService stats;
	private final MonitorService monitors;

	StatsController(StatsService stats, MonitorService monitors) {
		this.stats = stats;
		this.monitors = monitors;
	}

	@GetMapping("/uptime")
	Uptime uptime(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		monitors.find(CurrentUser.id(jwt), id);
		return stats.uptime(id);
	}

	@GetMapping("/response-times")
	List<ResponsePoint> responseTimes(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@RequestParam(defaultValue = "24") int hours) {
		monitors.find(CurrentUser.id(jwt), id);
		return stats.responseTimes(id, Math.clamp(hours, 1, 24 * 30));
	}

	@GetMapping("/checks")
	List<CheckRow> checks(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@RequestParam(defaultValue = "50") int limit) {
		monitors.find(CurrentUser.id(jwt), id);
		return stats.recentChecks(id, Math.clamp(limit, 1, 500));
	}

	@GetMapping("/daily")
	List<DayBar> daily(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@RequestParam(defaultValue = "90") int days) {
		monitors.find(CurrentUser.id(jwt), id);
		return stats.dailyBars(List.of(id), Math.clamp(days, 1, 365)).get(id);
	}
}
