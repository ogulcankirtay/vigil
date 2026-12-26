package com.oglcnkrty.vigil.monitor;

import java.time.Instant;
import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class MonitorDtos {

	private MonitorDtos() {
	}

	public record MonitorRequest(
			@NotBlank @Size(max = 100) String name,
			@NotNull MonitorType type,
			@Size(max = 2048) String url,
			String httpMethod,
			@Size(max = 50) String expectedStatus,
			@Size(max = 500) String keyword,
			@Size(max = 255) String host,
			@Min(1) @Max(65535) Integer port,
			@NotNull @Max(86_400) Integer intervalSeconds,
			@Min(500) @Max(30_000) Integer timeoutMs,
			@Min(1) @Max(10) Integer failureThreshold,
			Set<Long> channelIds) {
	}

	public record MonitorResponse(
			Long id,
			String name,
			MonitorType type,
			String url,
			String httpMethod,
			String expectedStatus,
			String keyword,
			String host,
			Integer port,
			String heartbeatUrl,
			int intervalSeconds,
			int timeoutMs,
			int failureThreshold,
			boolean paused,
			/** PENDING, UP, DOWN or PAUSED. */
			String status,
			Instant lastCheckedAt,
			Integer lastResponseMs,
			String lastMessage,
			Instant sslExpiresAt,
			Instant statusChangedAt,
			Double uptime24h,
			Set<Long> channelIds,
			Instant createdAt) {
	}
}
