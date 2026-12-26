package com.oglcnkrty.vigil.monitor;

import java.util.Set;

import com.oglcnkrty.vigil.config.VigilProperties;
import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorResponse;

import org.springframework.stereotype.Component;

@Component
public class MonitorMapper {

	private final VigilProperties properties;

	MonitorMapper(VigilProperties properties) {
		this.properties = properties;
	}

	public MonitorResponse toResponse(Monitor m, Double uptime24h) {
		String heartbeatUrl = m.getHeartbeatToken() == null ? null
				: properties.publicUrl() + "/api/heartbeat/" + m.getHeartbeatToken();
		String status = m.isPaused() ? "PAUSED" : m.getStatus().name();
		return new MonitorResponse(m.getId(), m.getName(), m.getType(), m.getUrl(), m.getHttpMethod(),
				m.getExpectedStatus(), m.getKeyword(), m.getHost(), m.getPort(), heartbeatUrl,
				m.getIntervalSeconds(), m.getTimeoutMs(), m.getFailureThreshold(), m.isPaused(), status,
				m.getLastCheckedAt(), m.getLastResponseMs(), m.getLastMessage(), m.getSslExpiresAt(),
				m.getStatusChangedAt(), uptime24h, Set.copyOf(m.getChannelIds()), m.getCreatedAt());
	}
}
