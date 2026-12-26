package com.oglcnkrty.vigil.statuspage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.oglcnkrty.vigil.common.BadRequestException;
import com.oglcnkrty.vigil.common.ConflictException;
import com.oglcnkrty.vigil.common.NotFoundException;
import com.oglcnkrty.vigil.incident.IncidentRepository;
import com.oglcnkrty.vigil.monitor.Monitor;
import com.oglcnkrty.vigil.monitor.MonitorRepository;
import com.oglcnkrty.vigil.monitor.MonitorStatus;
import com.oglcnkrty.vigil.stats.StatsService;
import com.oglcnkrty.vigil.stats.StatsService.DayBar;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class StatusPageService {

	record StatusPageRequest(
			@NotBlank @Size(min = 3, max = 60) String slug,
			@NotBlank @Size(max = 100) String title,
			@Size(max = 500) String description,
			@NotNull List<Long> monitorIds) {
	}

	record StatusPageResponse(Long id, String slug, String title, String description, List<Long> monitorIds) {

		static StatusPageResponse of(StatusPage p) {
			return new StatusPageResponse(p.getId(), p.getSlug(), p.getTitle(), p.getDescription(),
					List.copyOf(p.getMonitorIds()));
		}
	}

	/** What the public sees: names and health only, never URLs, hosts or ids of other resources. */
	record PublicStatusPage(String title, String description, String overallStatus, List<PublicMonitor> monitors,
			List<PublicIncident> incidents, Instant generatedAt) {
	}

	record PublicMonitor(String name, String status, Double uptime90d, List<PublicDay> days) {
	}

	record PublicDay(LocalDate day, Double uptime) {
	}

	record PublicIncident(String monitorName, Instant startedAt, Instant resolvedAt, String cause) {
	}

	private static final Pattern SLUG = Pattern.compile("^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?$");
	private static final int DAYS = 90;

	private final StatusPageRepository pages;
	private final MonitorRepository monitors;
	private final IncidentRepository incidents;
	private final StatsService stats;
	private final Clock clock;

	StatusPageService(StatusPageRepository pages, MonitorRepository monitors, IncidentRepository incidents,
			StatsService stats, Clock clock) {
		this.pages = pages;
		this.monitors = monitors;
		this.incidents = incidents;
		this.stats = stats;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	List<StatusPageResponse> list(long ownerId) {
		return pages.findByOwnerIdOrderByTitleAsc(ownerId).stream().map(StatusPageResponse::of).toList();
	}

	@Transactional
	StatusPageResponse create(long ownerId, StatusPageRequest request) {
		StatusPage page = new StatusPage(ownerId, clock.instant());
		apply(page, request, ownerId);
		return StatusPageResponse.of(pages.save(page));
	}

	@Transactional
	StatusPageResponse update(long ownerId, long id, StatusPageRequest request) {
		StatusPage page = find(ownerId, id);
		// Clear and flush first: rewriting an ordered element collection in place can
		// collide with the (page, monitor) primary key when monitors swap positions.
		page.getMonitorIds().clear();
		pages.saveAndFlush(page);
		apply(page, request, ownerId);
		return StatusPageResponse.of(page);
	}

	@Transactional
	void delete(long ownerId, long id) {
		pages.delete(find(ownerId, id));
	}

	@Transactional(readOnly = true)
	PublicStatusPage publicView(String slug) {
		StatusPage page = pages.findBySlug(slug).orElseThrow(() -> new NotFoundException("Status page"));
		Map<Long, Monitor> byId = monitors.findByIdIn(page.getMonitorIds()).stream()
			.collect(Collectors.toMap(Monitor::getId, Function.identity()));
		List<Monitor> ordered = page.getMonitorIds().stream().map(byId::get).filter(m -> m != null).toList();
		Map<Long, List<DayBar>> bars = stats.dailyBars(ordered.stream().map(Monitor::getId).toList(), DAYS);

		List<PublicMonitor> publicMonitors = ordered.stream().map(m -> {
			List<DayBar> days = bars.get(m.getId());
			long checks = days.stream().mapToLong(DayBar::checks).sum();
			double weighted = days.stream().filter(d -> d.uptime() != null).mapToDouble(d -> d.uptime() * d.checks()).sum();
			Double uptime = checks == 0 ? null : Math.round(weighted / checks * 1000.0) / 1000.0;
			String status = m.isPaused() ? "PAUSED" : m.getStatus().name();
			return new PublicMonitor(m.getName(), status, uptime,
					days.stream().map(d -> new PublicDay(d.day(), d.uptime())).toList());
		}).toList();

		Map<Long, String> names = ordered.stream().collect(Collectors.toMap(Monitor::getId, Monitor::getName));
		List<PublicIncident> recent = names.isEmpty() ? List.of()
				: incidents.findRecent(names.keySet(), clock.instant().minus(Duration.ofDays(14))).stream()
					.map(i -> new PublicIncident(names.get(i.getMonitorId()), i.getStartedAt(), i.getResolvedAt(),
							i.getCause()))
					.toList();

		return new PublicStatusPage(page.getTitle(), page.getDescription(), overall(ordered), publicMonitors, recent,
				clock.instant());
	}

	private static String overall(List<Monitor> monitors) {
		List<Monitor> active = monitors.stream().filter(m -> !m.isPaused()).toList();
		long down = active.stream().filter(m -> m.getStatus() == MonitorStatus.DOWN).count();
		if (active.isEmpty() || active.stream().allMatch(m -> m.getStatus() == MonitorStatus.PENDING)) {
			return "UNKNOWN";
		}
		if (down == 0) {
			return "OPERATIONAL";
		}
		return down == active.size() ? "MAJOR_OUTAGE" : "PARTIAL_OUTAGE";
	}

	private StatusPage find(long ownerId, long id) {
		return pages.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new NotFoundException("Status page"));
	}

	private void apply(StatusPage page, StatusPageRequest r, long ownerId) {
		String slug = r.slug().trim().toLowerCase();
		if (!SLUG.matcher(slug).matches()) {
			throw new BadRequestException("slug may contain lowercase letters, digits and dashes");
		}
		if (!slug.equals(page.getSlug()) && pages.existsBySlug(slug)) {
			throw new ConflictException("This slug is already taken");
		}
		List<Long> ids = List.copyOf(new LinkedHashSet<>(r.monitorIds()));
		if (!ids.isEmpty() && monitors.countByIdInAndOwnerId(ids, ownerId) != ids.size()) {
			throw new BadRequestException("Unknown monitor");
		}
		page.setSlug(slug);
		page.setTitle(r.title().trim());
		page.setDescription(r.description() == null ? null : r.description().trim());
		page.getMonitorIds().clear();
		page.getMonitorIds().addAll(ids);
	}
}
