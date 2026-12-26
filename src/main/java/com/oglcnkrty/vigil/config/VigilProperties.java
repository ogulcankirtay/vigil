package com.oglcnkrty.vigil.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All application settings live under the {@code vigil.*} prefix.
 */
@ConfigurationProperties("vigil")
public record VigilProperties(
		@DefaultValue("http://localhost:5173") String publicUrl,
		@DefaultValue Jwt jwt,
		@DefaultValue Checks checks,
		@DefaultValue Notifications notifications) {

	public record Jwt(
			@DefaultValue("dev-only-secret-change-me-dev-only-secret-change-me") String secret,
			@DefaultValue("15m") Duration accessTokenTtl,
			@DefaultValue("30d") Duration refreshTokenTtl) {
	}

	public record Checks(
			/** How often the scheduler looks for due monitors. */
			@DefaultValue("1s") Duration pollInterval,
			/** Maximum monitors claimed per poll by one instance. */
			@DefaultValue("100") int batchSize,
			/** Upper bound for checks running at the same time on one instance. */
			@DefaultValue("200") int maxConcurrentChecks,
			@DefaultValue("30") int minIntervalSeconds,
			@DefaultValue("50") int maxMonitorsPerUser,
			/**
			 * Whether monitors may target loopback/private addresses. Fine for a self-hosted
			 * install on a private network; turn off on a public multi-user instance (SSRF).
			 */
			@DefaultValue("true") boolean allowPrivateTargets,
			/** Raw check results older than this are deleted; daily stats are kept. */
			@DefaultValue("30") int retentionDays) {
	}

	public record Notifications(
			@DefaultValue("vigil@localhost") String fromAddress,
			@DefaultValue("6") int maxAttempts,
			@DefaultValue("2s") Duration pollInterval) {
	}
}
