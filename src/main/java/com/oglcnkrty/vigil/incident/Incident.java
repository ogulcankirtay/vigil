package com.oglcnkrty.vigil.incident;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "incidents")
public class Incident {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "monitor_id", nullable = false, updatable = false)
	private Long monitorId;

	@Column(name = "started_at", nullable = false, updatable = false)
	private Instant startedAt;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	private String cause;

	protected Incident() {
	}

	public Incident(Long monitorId, Instant startedAt, String cause) {
		this.monitorId = monitorId;
		this.startedAt = startedAt;
		this.cause = cause;
	}

	public Duration resolve(Instant now) {
		this.resolvedAt = now;
		return Duration.between(startedAt, now);
	}

	public Long getId() {
		return id;
	}

	public Long getMonitorId() {
		return monitorId;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getResolvedAt() {
		return resolvedAt;
	}

	public String getCause() {
		return cause;
	}
}
