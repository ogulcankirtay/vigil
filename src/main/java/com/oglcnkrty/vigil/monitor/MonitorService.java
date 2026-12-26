package com.oglcnkrty.vigil.monitor;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.oglcnkrty.vigil.common.BadRequestException;
import com.oglcnkrty.vigil.common.ConflictException;
import com.oglcnkrty.vigil.common.NotFoundException;
import com.oglcnkrty.vigil.config.VigilProperties;
import com.oglcnkrty.vigil.live.MonitorChangedEvent;
import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorRequest;
import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorResponse;
import com.oglcnkrty.vigil.notify.ChannelRepository;
import com.oglcnkrty.vigil.stats.StatsService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonitorService {

	private static final Set<String> HTTP_METHODS = Set.of("GET", "HEAD", "POST");
	private static final SecureRandom RANDOM = new SecureRandom();

	private final MonitorRepository monitors;
	private final ChannelRepository channels;
	private final StatsService stats;
	private final MonitorMapper mapper;
	private final VigilProperties properties;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	MonitorService(MonitorRepository monitors, ChannelRepository channels, StatsService stats, MonitorMapper mapper,
			VigilProperties properties, ApplicationEventPublisher events, Clock clock) {
		this.monitors = monitors;
		this.channels = channels;
		this.stats = stats;
		this.mapper = mapper;
		this.properties = properties;
		this.events = events;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<MonitorResponse> list(long ownerId) {
		List<Monitor> all = monitors.findByOwnerIdOrderByNameAsc(ownerId);
		Map<Long, Double> uptime = stats.uptime24h(all.stream().map(Monitor::getId).toList());
		return all.stream().map(m -> mapper.toResponse(m, uptime.get(m.getId()))).toList();
	}

	@Transactional(readOnly = true)
	public MonitorResponse get(long ownerId, long id) {
		Monitor monitor = find(ownerId, id);
		return mapper.toResponse(monitor, stats.uptime24h(List.of(id)).get(id));
	}

	@Transactional
	public MonitorResponse create(long ownerId, MonitorRequest request) {
		if (monitors.countByOwnerId(ownerId) >= properties.checks().maxMonitorsPerUser()) {
			throw new ConflictException("Monitor limit reached (" + properties.checks().maxMonitorsPerUser() + ")");
		}
		Monitor monitor = new Monitor(ownerId, request.type(), clock.instant());
		apply(monitor, request, ownerId);
		if (monitor.getType() == MonitorType.HEARTBEAT) {
			byte[] bytes = new byte[16];
			RANDOM.nextBytes(bytes);
			monitor.setHeartbeatToken(HexFormat.of().formatHex(bytes));
		}
		monitor.resetState(clock.instant());
		return mapper.toResponse(monitors.save(monitor), null);
	}

	@Transactional
	public MonitorResponse update(long ownerId, long id, MonitorRequest request) {
		Monitor monitor = find(ownerId, id);
		if (request.type() != monitor.getType()) {
			throw new BadRequestException("The type of a monitor cannot be changed");
		}
		String targetBefore = target(monitor);
		apply(monitor, request, ownerId);
		if (!Objects.equals(targetBefore, target(monitor))) {
			// A different target says nothing about the old one's health: start over.
			monitor.resetState(clock.instant());
		}
		return publish(monitor);
	}

	@Transactional
	public MonitorResponse setPaused(long ownerId, long id, boolean paused) {
		Monitor monitor = find(ownerId, id);
		if (monitor.isPaused() != paused) {
			monitor.setPaused(paused);
			if (!paused) {
				monitor.resetState(clock.instant());
			}
		}
		return publish(monitor);
	}

	/** Other open dashboards of the owner learn about edits right away, not at the next check. */
	private MonitorResponse publish(Monitor monitor) {
		MonitorResponse response = mapper.toResponse(monitor, stats.uptime24h(List.of(monitor.getId())).get(monitor.getId()));
		events.publishEvent(new MonitorChangedEvent(monitor.getOwnerId(), response));
		return response;
	}

	@Transactional
	public void delete(long ownerId, long id) {
		monitors.delete(find(ownerId, id));
	}

	public Monitor find(long ownerId, long id) {
		return monitors.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new NotFoundException("Monitor"));
	}

	private void apply(Monitor monitor, MonitorRequest r, long ownerId) {
		int minInterval = properties.checks().minIntervalSeconds();
		if (r.intervalSeconds() < minInterval) {
			throw new BadRequestException("intervalSeconds must be at least " + minInterval);
		}
		int timeoutMs = r.timeoutMs() == null ? 10_000 : r.timeoutMs();
		if (timeoutMs >= r.intervalSeconds() * 1000) {
			throw new BadRequestException("timeoutMs must be shorter than the interval");
		}
		monitor.setName(r.name().trim());
		monitor.setIntervalSeconds(r.intervalSeconds());
		monitor.setTimeoutMs(timeoutMs);
		monitor.setFailureThreshold(r.failureThreshold() == null ? 2 : r.failureThreshold());

		switch (monitor.getType()) {
			case HTTP, KEYWORD -> {
				monitor.setUrl(validUrl(r.url()));
				String method = r.httpMethod() == null ? "GET" : r.httpMethod().toUpperCase();
				if (!HTTP_METHODS.contains(method)) {
					throw new BadRequestException("httpMethod must be one of " + HTTP_METHODS);
				}
				monitor.setHttpMethod(method);
				String expected = r.expectedStatus() == null ? "200-299" : r.expectedStatus().trim();
				ExpectedStatus.parse(expected);
				monitor.setExpectedStatus(expected);
				if (monitor.getType() == MonitorType.KEYWORD) {
					if (r.keyword() == null || r.keyword().isBlank()) {
						throw new BadRequestException("keyword is required for KEYWORD monitors");
					}
					if ("HEAD".equals(method)) {
						throw new BadRequestException("KEYWORD monitors need a response body, HEAD is not allowed");
					}
					monitor.setKeyword(r.keyword());
				}
			}
			case TCP -> {
				if (r.host() == null || r.host().isBlank() || r.port() == null) {
					throw new BadRequestException("host and port are required for TCP monitors");
				}
				monitor.setHost(r.host().trim());
				monitor.setPort(r.port());
			}
			case HEARTBEAT -> {
				// Nothing to configure: the interval is the expected ping period.
			}
		}

		Set<Long> channelIds = r.channelIds() == null ? Set.of() : r.channelIds();
		if (!channelIds.isEmpty() && channels.countByIdInAndOwnerId(channelIds, ownerId) != channelIds.size()) {
			throw new BadRequestException("Unknown notification channel");
		}
		monitor.getChannelIds().clear();
		monitor.getChannelIds().addAll(channelIds);
	}

	private static String validUrl(String url) {
		if (url == null || url.isBlank()) {
			throw new BadRequestException("url is required for HTTP monitors");
		}
		try {
			URI uri = URI.create(url.trim());
			if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) {
				throw new IllegalArgumentException();
			}
			return uri.toString();
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("url must be an absolute http(s) URL");
		}
	}

	private static String target(Monitor m) {
		return String.join("|", String.valueOf(m.getUrl()), String.valueOf(m.getHttpMethod()),
				String.valueOf(m.getExpectedStatus()), String.valueOf(m.getKeyword()), String.valueOf(m.getHost()),
				String.valueOf(m.getPort()));
	}
}
