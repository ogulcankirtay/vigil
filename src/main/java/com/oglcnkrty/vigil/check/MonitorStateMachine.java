package com.oglcnkrty.vigil.check;

import com.oglcnkrty.vigil.monitor.MonitorStatus;

/**
 * Decides a monitor's status from its previous state and the latest check.
 * A single failure is not enough to alert: the monitor goes DOWN only after
 * {@code failureThreshold} consecutive failures, which filters out network blips.
 * One success is enough to recover.
 */
public final class MonitorStateMachine {

	public enum Event {
		NONE, WENT_DOWN, RECOVERED
	}

	public record Transition(MonitorStatus status, int consecutiveFailures, Event event) {
	}

	private MonitorStateMachine() {
	}

	public static Transition next(MonitorStatus current, int consecutiveFailures, int failureThreshold,
			boolean success) {
		if (success) {
			Event event = current == MonitorStatus.DOWN ? Event.RECOVERED : Event.NONE;
			return new Transition(MonitorStatus.UP, 0, event);
		}
		int failures = consecutiveFailures + 1;
		if (current != MonitorStatus.DOWN && failures >= failureThreshold) {
			return new Transition(MonitorStatus.DOWN, failures, Event.WENT_DOWN);
		}
		return new Transition(current, failures, Event.NONE);
	}
}
