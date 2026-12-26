package com.oglcnkrty.vigil.notify;

/**
 * Delivers one message to one channel. Throwing means "retry later".
 */
public interface NotificationSender {

	ChannelType type();

	void send(Delivery delivery) throws Exception;

	record Delivery(long outboxId, String eventType, Long monitorId, String target, String secret, String subject,
			String body) {
	}
}
