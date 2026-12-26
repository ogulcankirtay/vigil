package com.oglcnkrty.vigil.monitor;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A monitor holds the user's configuration plus the runtime state written by the
 * check pipeline. Concurrent edits are guarded by optimistic locking ({@link Version}).
 */
@Entity
@Table(name = "monitors")
public class Monitor {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "owner_id", nullable = false, updatable = false)
	private Long ownerId;

	private String name;

	@Enumerated(EnumType.STRING)
	private MonitorType type;

	private String url;

	@Column(name = "http_method")
	private String httpMethod = "GET";

	@Column(name = "expected_status")
	private String expectedStatus = "200-299";

	private String keyword;

	private String host;

	private Integer port;

	@Column(name = "heartbeat_token")
	private String heartbeatToken;

	@Column(name = "interval_seconds")
	private int intervalSeconds;

	@Column(name = "timeout_ms")
	private int timeoutMs = 10_000;

	@Column(name = "failure_threshold")
	private int failureThreshold = 2;

	private boolean paused;

	@Enumerated(EnumType.STRING)
	private MonitorStatus status = MonitorStatus.PENDING;

	@Column(name = "consecutive_failures")
	private int consecutiveFailures;

	@Column(name = "last_checked_at")
	private Instant lastCheckedAt;

	@Column(name = "last_response_ms")
	private Integer lastResponseMs;

	@Column(name = "last_message")
	private String lastMessage;

	@Column(name = "last_ping_at")
	private Instant lastPingAt;

	@Column(name = "ssl_expires_at")
	private Instant sslExpiresAt;

	@Column(name = "next_check_at")
	private Instant nextCheckAt;

	@Column(name = "status_changed_at")
	private Instant statusChangedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Version
	private long version;

	@ElementCollection
	@CollectionTable(name = "monitor_channels", joinColumns = @JoinColumn(name = "monitor_id"))
	@Column(name = "channel_id")
	private Set<Long> channelIds = new HashSet<>();

	protected Monitor() {
	}

	public Monitor(Long ownerId, MonitorType type, Instant createdAt) {
		this.ownerId = ownerId;
		this.type = type;
		this.createdAt = createdAt;
		this.nextCheckAt = createdAt;
	}

	/** Called by the check pipeline after every check. */
	public void recordCheck(Instant checkedAt, Integer responseMs, String message, Instant sslExpiresAt) {
		this.lastCheckedAt = checkedAt;
		this.lastResponseMs = responseMs;
		this.lastMessage = message;
		if (sslExpiresAt != null) {
			this.sslExpiresAt = sslExpiresAt;
		}
	}

	public void applyState(MonitorStatus newStatus, int consecutiveFailures, Instant now) {
		if (newStatus != this.status) {
			this.statusChangedAt = now;
		}
		this.status = newStatus;
		this.consecutiveFailures = consecutiveFailures;
	}

	/** Forget runtime state, e.g. after the target was edited or the monitor resumed. */
	public void resetState(Instant now) {
		this.status = MonitorStatus.PENDING;
		this.consecutiveFailures = 0;
		this.statusChangedAt = now;
		this.nextCheckAt = type == MonitorType.HEARTBEAT ? now.plusSeconds(intervalSeconds) : now;
	}

	// --- getters / setters ---------------------------------------------------

	public Long getId() {
		return id;
	}

	public Long getOwnerId() {
		return ownerId;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public MonitorType getType() {
		return type;
	}

	public String getUrl() {
		return url;
	}

	public void setUrl(String url) {
		this.url = url;
	}

	public String getHttpMethod() {
		return httpMethod;
	}

	public void setHttpMethod(String httpMethod) {
		this.httpMethod = httpMethod;
	}

	public String getExpectedStatus() {
		return expectedStatus;
	}

	public void setExpectedStatus(String expectedStatus) {
		this.expectedStatus = expectedStatus;
	}

	public String getKeyword() {
		return keyword;
	}

	public void setKeyword(String keyword) {
		this.keyword = keyword;
	}

	public String getHost() {
		return host;
	}

	public void setHost(String host) {
		this.host = host;
	}

	public Integer getPort() {
		return port;
	}

	public void setPort(Integer port) {
		this.port = port;
	}

	public String getHeartbeatToken() {
		return heartbeatToken;
	}

	public void setHeartbeatToken(String heartbeatToken) {
		this.heartbeatToken = heartbeatToken;
	}

	public int getIntervalSeconds() {
		return intervalSeconds;
	}

	public void setIntervalSeconds(int intervalSeconds) {
		this.intervalSeconds = intervalSeconds;
	}

	public int getTimeoutMs() {
		return timeoutMs;
	}

	public void setTimeoutMs(int timeoutMs) {
		this.timeoutMs = timeoutMs;
	}

	public int getFailureThreshold() {
		return failureThreshold;
	}

	public void setFailureThreshold(int failureThreshold) {
		this.failureThreshold = failureThreshold;
	}

	public boolean isPaused() {
		return paused;
	}

	public void setPaused(boolean paused) {
		this.paused = paused;
	}

	public MonitorStatus getStatus() {
		return status;
	}

	public int getConsecutiveFailures() {
		return consecutiveFailures;
	}

	public Instant getLastCheckedAt() {
		return lastCheckedAt;
	}

	public Integer getLastResponseMs() {
		return lastResponseMs;
	}

	public String getLastMessage() {
		return lastMessage;
	}

	public Instant getLastPingAt() {
		return lastPingAt;
	}

	public Instant getSslExpiresAt() {
		return sslExpiresAt;
	}

	public Instant getNextCheckAt() {
		return nextCheckAt;
	}

	public Instant getStatusChangedAt() {
		return statusChangedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Set<Long> getChannelIds() {
		return channelIds;
	}
}
