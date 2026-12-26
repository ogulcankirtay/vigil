package com.oglcnkrty.vigil.notify;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class OutboxDispatcherTest {

	@Test
	void backoffDoublesAndIsCapped() {
		assertThat(OutboxDispatcher.backoff(1)).isEqualTo(Duration.ofSeconds(15));
		assertThat(OutboxDispatcher.backoff(2)).isEqualTo(Duration.ofSeconds(30));
		assertThat(OutboxDispatcher.backoff(5)).isEqualTo(Duration.ofSeconds(240));
		assertThat(OutboxDispatcher.backoff(30)).isEqualTo(Duration.ofHours(1));
	}
}
