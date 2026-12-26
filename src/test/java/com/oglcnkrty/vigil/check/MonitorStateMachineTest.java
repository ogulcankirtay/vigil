package com.oglcnkrty.vigil.check;

import static com.oglcnkrty.vigil.check.MonitorStateMachine.next;
import static org.assertj.core.api.Assertions.assertThat;

import com.oglcnkrty.vigil.check.MonitorStateMachine.Event;
import com.oglcnkrty.vigil.check.MonitorStateMachine.Transition;
import com.oglcnkrty.vigil.monitor.MonitorStatus;
import org.junit.jupiter.api.Test;

class MonitorStateMachineTest {

	@Test
	void firstSuccessMovesPendingToUpWithoutAlert() {
		assertThat(next(MonitorStatus.PENDING, 0, 2, true))
			.isEqualTo(new Transition(MonitorStatus.UP, 0, Event.NONE));
	}

	@Test
	void singleFailureBelowThresholdKeepsStatus() {
		assertThat(next(MonitorStatus.UP, 0, 2, false))
			.isEqualTo(new Transition(MonitorStatus.UP, 1, Event.NONE));
	}

	@Test
	void reachingThresholdGoesDownOnce() {
		Transition down = next(MonitorStatus.UP, 1, 2, false);
		assertThat(down).isEqualTo(new Transition(MonitorStatus.DOWN, 2, Event.WENT_DOWN));
		// further failures do not alert again
		assertThat(next(down.status(), down.consecutiveFailures(), 2, false))
			.isEqualTo(new Transition(MonitorStatus.DOWN, 3, Event.NONE));
	}

	@Test
	void newMonitorThatFailsAlertsToo() {
		assertThat(next(MonitorStatus.PENDING, 0, 1, false).event()).isEqualTo(Event.WENT_DOWN);
	}

	@Test
	void successAfterDownRecoversAndResetsCounter() {
		assertThat(next(MonitorStatus.DOWN, 5, 2, true))
			.isEqualTo(new Transition(MonitorStatus.UP, 0, Event.RECOVERED));
	}

	@Test
	void flappingBelowThresholdNeverAlerts() {
		Transition t = new Transition(MonitorStatus.UP, 0, Event.NONE);
		for (int i = 0; i < 10; i++) {
			t = next(t.status(), t.consecutiveFailures(), 3, i % 2 == 0);
			assertThat(t.event()).isEqualTo(Event.NONE);
		}
	}
}
