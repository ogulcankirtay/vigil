package com.oglcnkrty.vigil.check;

import java.time.Clock;
import java.time.Instant;

import com.oglcnkrty.vigil.monitor.MonitorType;

import org.springframework.stereotype.Component;

/**
 * Heartbeat monitors are passive: the monitored job calls its ping URL, and this check
 * only asks whether a ping arrived within the last interval.
 */
@Component
class HeartbeatChecker implements MonitorChecker {

	private final Clock clock;

	HeartbeatChecker(Clock clock) {
		this.clock = clock;
	}

	@Override
	public boolean supports(MonitorType type) {
		return type == MonitorType.HEARTBEAT;
	}

	@Override
	public CheckOutcome check(MonitorTarget target) {
		Instant cutoff = clock.instant().minusSeconds(target.intervalSeconds());
		if (target.lastPingAt() != null && !target.lastPingAt().isBefore(cutoff)) {
			return CheckOutcome.up(null, null, "Last ping " + target.lastPingAt(), null);
		}
		return CheckOutcome.down(null, null, "No ping received in the last " + target.intervalSeconds() + " s");
	}
}
