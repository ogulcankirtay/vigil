package com.oglcnkrty.vigil.check;

import com.oglcnkrty.vigil.config.VigilProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes raw data past its retention window in small batches, so the nightly cleanup
 * never holds long locks. Daily stats are kept, so long-term uptime survives.
 */
@Component
class RetentionJob {

	private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);
	private static final int BATCH = 5_000;

	private final JdbcTemplate jdbc;
	private final VigilProperties properties;

	RetentionJob(JdbcTemplate jdbc, VigilProperties properties) {
		this.jdbc = jdbc;
		this.properties = properties;
	}

	@Scheduled(cron = "${vigil.retention.cron:0 17 3 * * *}", zone = "UTC")
	void purge() {
		int days = properties.checks().retentionDays();
		long results = deleteInBatches("""
				DELETE FROM check_results WHERE id IN (
				    SELECT id FROM check_results WHERE checked_at < now() - make_interval(days => ?) LIMIT ?)""", days);
		long outbox = deleteInBatches("""
				DELETE FROM notification_outbox WHERE id IN (
				    SELECT id FROM notification_outbox
				    WHERE status <> 'PENDING' AND created_at < now() - make_interval(days => ?) LIMIT ?)""", 14);
		jdbc.update("DELETE FROM refresh_tokens WHERE expires_at < now() - interval '7 days'");
		log.info("Retention: deleted {} check results and {} outbox rows", results, outbox);
	}

	private long deleteInBatches(String sql, int days) {
		long total = 0;
		int deleted;
		do {
			deleted = jdbc.update(sql, days, BATCH);
			total += deleted;
		}
		while (deleted == BATCH);
		return total;
	}
}
