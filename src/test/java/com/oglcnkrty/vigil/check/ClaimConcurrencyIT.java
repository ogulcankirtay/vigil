package com.oglcnkrty.vigil.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.oglcnkrty.vigil.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Simulates several application instances polling the same table at the same moment:
 * every due monitor must be claimed exactly once.
 */
@SpringBootTest(properties = {
		// keep the real scheduler out of the way; this test calls claim() itself
		"vigil.checks.poll-interval=1h",
		"vigil.notifications.enabled=false" })
@Import(TestcontainersConfiguration.class)
class ClaimConcurrencyIT {

	@Autowired
	CheckScheduler scheduler;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void concurrentPollersNeverClaimTheSameMonitorTwice() throws Exception {
		Long owner = jdbc.queryForObject("""
				INSERT INTO users (email, password_hash, display_name)
				VALUES ('claim-' || gen_random_uuid() || '@test.local', 'x', 'Claim') RETURNING id""", Long.class);
		int monitors = 500;
		jdbc.update("""
				INSERT INTO monitors (owner_id, name, type, host, port, interval_seconds, next_check_at)
				SELECT ?, 'm' || g, 'TCP', '127.0.0.1', 1, 300, now() - interval '1 second'
				FROM generate_series(1, ?) g""", owner, monitors);

		int pollers = 8;
		CountDownLatch start = new CountDownLatch(1);
		List<Long> claimed = Collections.synchronizedList(new ArrayList<>());
		try (ExecutorService pool = Executors.newFixedThreadPool(pollers)) {
			List<Future<?>> futures = new ArrayList<>();
			for (int i = 0; i < pollers; i++) {
				futures.add(pool.submit((Callable<Void>) () -> {
					start.await();
					List<MonitorTarget> batch;
					do {
						batch = scheduler.claim(25);
						batch.forEach(t -> claimed.add(t.id()));
					}
					while (!batch.isEmpty());
					return null;
				}));
			}
			start.countDown();
			for (Future<?> f : futures) {
				f.get();
			}
		}

		List<Long> mine = jdbc.queryForList("SELECT id FROM monitors WHERE owner_id = ?", Long.class, owner);
		assertThat(claimed).containsAll(mine);
		assertThat(claimed).doesNotHaveDuplicates();
	}
}
