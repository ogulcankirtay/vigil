package com.oglcnkrty.vigil.check;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ping endpoint for heartbeat monitors, e.g. {@code curl -fsS https://vigil.example.com/api/heartbeat/<token>}
 * at the end of a cron job. A ping to a DOWN monitor schedules an immediate check so the
 * recovery shows up within a second instead of after a full interval.
 */
@RestController
class HeartbeatController {

	private final JdbcTemplate jdbc;

	HeartbeatController(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@RequestMapping(path = "/api/heartbeat/{token}", method = { RequestMethod.GET, RequestMethod.POST, RequestMethod.HEAD })
	ResponseEntity<String> ping(@PathVariable String token) {
		int updated = jdbc.update("""
				UPDATE monitors
				SET last_ping_at = now(),
				    next_check_at = CASE WHEN status = 'DOWN' THEN now() ELSE next_check_at END
				WHERE heartbeat_token = ? AND type = 'HEARTBEAT' AND paused = FALSE""", token);
		return updated == 1 ? ResponseEntity.ok("OK") : ResponseEntity.notFound().build();
	}
}
