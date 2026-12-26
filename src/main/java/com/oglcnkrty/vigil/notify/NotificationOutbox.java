package com.oglcnkrty.vigil.notify;

import java.time.Duration;
import java.util.Collection;

import com.oglcnkrty.vigil.config.VigilProperties;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes alerts to the outbox table. Callers are already inside the transaction that
 * changed the monitor's state, so an alert exists if and only if that change committed.
 */
@Component
public class NotificationOutbox {

	public enum EventType {
		DOWN, UP, TEST
	}

	private final JdbcTemplate jdbc;
	private final VigilProperties properties;

	NotificationOutbox(JdbcTemplate jdbc, VigilProperties properties) {
		this.jdbc = jdbc;
		this.properties = properties;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueueDown(long monitorId, String monitorName, String target, String cause, Collection<Long> channelIds) {
		String subject = "[Vigil] " + monitorName + " is DOWN";
		String body = """
				%s is DOWN.

				Target: %s
				Reason: %s

				%s""".formatted(monitorName, target, cause, link(monitorId));
		enqueue(monitorId, EventType.DOWN, subject, body, channelIds);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueueUp(long monitorId, String monitorName, String target, Duration downtime,
			Collection<Long> channelIds) {
		String subject = "[Vigil] " + monitorName + " is back UP";
		String body = """
				%s is back UP after %s of downtime.

				Target: %s

				%s""".formatted(monitorName, human(downtime), target, link(monitorId));
		enqueue(monitorId, EventType.UP, subject, body, channelIds);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueueTest(long channelId, String channelName) {
		jdbc.update("""
				INSERT INTO notification_outbox (channel_id, event_type, subject, body)
				VALUES (?, 'TEST', ?, ?)""", channelId, "[Vigil] Test notification",
				"This is a test notification for the channel \"" + channelName + "\". If you can read it, alerts will reach you here.");
	}

	private void enqueue(long monitorId, EventType type, String subject, String body, Collection<Long> channelIds) {
		if (channelIds.isEmpty()) {
			return;
		}
		// Only enabled channels; one row per channel so each retries independently.
		jdbc.update("""
				INSERT INTO notification_outbox (channel_id, monitor_id, event_type, subject, body)
				SELECT c.id, ?, ?, ?, ? FROM notification_channels c
				WHERE c.id = ANY (?) AND c.enabled""", monitorId, type.name(), subject, body,
				channelIds.toArray(Long[]::new));
	}

	private String link(long monitorId) {
		return properties.publicUrl() + "/monitors/" + monitorId;
	}

	static String human(Duration d) {
		long s = d.toSeconds();
		if (s < 60) {
			return s + "s";
		}
		if (s < 3600) {
			return (s / 60) + "m " + (s % 60) + "s";
		}
		return (s / 3600) + "h " + ((s % 3600) / 60) + "m";
	}
}
