package com.oglcnkrty.vigil.check;

import java.time.Instant;

import com.oglcnkrty.vigil.monitor.MonitorType;

/**
 * Immutable snapshot of what to check, taken when the scheduler claims a monitor.
 * Checks run outside any transaction and only see this snapshot.
 */
public record MonitorTarget(
		long id,
		MonitorType type,
		String url,
		String httpMethod,
		String expectedStatus,
		String keyword,
		String host,
		Integer port,
		int intervalSeconds,
		int timeoutMs,
		Instant lastPingAt) {
}
