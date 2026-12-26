package com.oglcnkrty.vigil.check;

import java.time.Instant;

public record CheckOutcome(
		boolean success,
		Integer responseTimeMs,
		Integer statusCode,
		String message,
		Instant sslExpiresAt) {

	public static CheckOutcome up(Integer responseTimeMs, Integer statusCode, String message, Instant sslExpiresAt) {
		return new CheckOutcome(true, responseTimeMs, statusCode, message, sslExpiresAt);
	}

	public static CheckOutcome down(Integer responseTimeMs, Integer statusCode, String message) {
		return new CheckOutcome(false, responseTimeMs, statusCode, message, null);
	}

	/** Messages end up in the database and in alerts; keep them bounded. */
	public String boundedMessage() {
		if (message == null) {
			return null;
		}
		return message.length() <= 500 ? message : message.substring(0, 497) + "...";
	}
}
