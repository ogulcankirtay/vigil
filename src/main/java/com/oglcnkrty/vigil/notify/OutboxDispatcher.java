package com.oglcnkrty.vigil.notify;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.oglcnkrty.vigil.config.VigilProperties;
import com.oglcnkrty.vigil.notify.NotificationSender.Delivery;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Delivers outbox rows. Rows are claimed with {@code FOR UPDATE SKIP LOCKED} and leased
 * for a few minutes, so several instances can dispatch in parallel without sending a
 * message twice; a crashed instance's lease simply expires. Failures are retried with
 * exponential backoff until {@code maxAttempts}.
 */
@Component
@ConditionalOnProperty(name = "vigil.notifications.enabled", havingValue = "true", matchIfMissing = true)
class OutboxDispatcher {

	private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
	private static final int BATCH = 50;

	private final JdbcTemplate jdbc;
	private final TransactionTemplate tx;
	private final Map<ChannelType, NotificationSender> senders = new EnumMap<>(ChannelType.class);
	private final VigilProperties properties;
	private final MeterRegistry meters;

	OutboxDispatcher(JdbcTemplate jdbc, TransactionTemplate tx, List<NotificationSender> senders,
			VigilProperties properties, MeterRegistry meters) {
		this.jdbc = jdbc;
		this.tx = tx;
		senders.forEach(s -> this.senders.put(s.type(), s));
		this.properties = properties;
		this.meters = meters;
	}

	private record Claimed(Delivery delivery, ChannelType type, int attempts, boolean channelEnabled) {
	}

	@Scheduled(fixedDelayString = "${vigil.notifications.poll-interval:2s}")
	void dispatch() {
		List<Claimed> batch = tx.execute(status -> jdbc.query("""
				WITH due AS (
				    SELECT id FROM notification_outbox
				    WHERE status = 'PENDING' AND next_attempt_at <= now()
				    ORDER BY next_attempt_at
				    LIMIT ?
				    FOR UPDATE SKIP LOCKED)
				UPDATE notification_outbox o
				SET next_attempt_at = now() + interval '5 minutes'
				FROM due, notification_channels c
				WHERE o.id = due.id AND c.id = o.channel_id
				RETURNING o.id, o.event_type, o.monitor_id, o.subject, o.body, o.attempts,
				          c.type, c.target, c.secret, c.enabled""",
				(rs, i) -> new Claimed(
						new Delivery(rs.getLong("id"), rs.getString("event_type"), (Long) rs.getObject("monitor_id"),
								rs.getString("target"), rs.getString("secret"), rs.getString("subject"),
								rs.getString("body")),
						ChannelType.valueOf(rs.getString("type")), rs.getInt("attempts"), rs.getBoolean("enabled")),
				BATCH));
		if (batch == null) {
			return;
		}
		for (Claimed claimed : batch) {
			deliver(claimed);
		}
	}

	private void deliver(Claimed c) {
		long id = c.delivery().outboxId();
		if (!c.channelEnabled()) {
			jdbc.update("UPDATE notification_outbox SET status = 'FAILED', last_error = 'Channel disabled' WHERE id = ?", id);
			return;
		}
		try {
			senders.get(c.type()).send(c.delivery());
			jdbc.update("UPDATE notification_outbox SET status = 'SENT', sent_at = now(), attempts = attempts + 1 WHERE id = ?", id);
			meters.counter("vigil.notifications", "channel", c.type().name(), "result", "sent").increment();
		}
		catch (Exception e) {
			int attempts = c.attempts() + 1;
			String error = String.valueOf(e.getMessage());
			error = error.length() > 1000 ? error.substring(0, 1000) : error;
			if (attempts >= properties.notifications().maxAttempts()) {
				jdbc.update("UPDATE notification_outbox SET status = 'FAILED', attempts = ?, last_error = ? WHERE id = ?",
						attempts, error, id);
				meters.counter("vigil.notifications", "channel", c.type().name(), "result", "failed").increment();
				log.warn("Giving up on notification {} via {} after {} attempts: {}", id, c.type(), attempts, error);
			}
			else {
				Duration backoff = backoff(attempts);
				jdbc.update("""
						UPDATE notification_outbox
						SET attempts = ?, last_error = ?, next_attempt_at = now() + make_interval(secs => ?)
						WHERE id = ?""", attempts, error, backoff.toSeconds(), id);
				log.info("Notification {} via {} failed (attempt {}), retrying in {}s: {}", id, c.type(), attempts,
						backoff.toSeconds(), error);
			}
		}
	}

	/** 15s, 30s, 1m, 2m, 4m... capped at one hour. */
	static Duration backoff(int attempts) {
		long seconds = 15L << Math.min(attempts - 1, 8);
		return Duration.ofSeconds(Math.min(seconds, 3600));
	}
}
