package com.oglcnkrty.vigil.stats;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Read-side queries. Short windows (24h) come from raw check results; longer windows
 * come from the daily rollup so they stay cheap no matter how many checks were run.
 * Days are UTC days.
 */
@Service
public class StatsService {

	public record Uptime(Double last24h, Double last7d, Double last30d, Double last90d, Integer avgResponseMs24h) {
	}

	public record DayBar(LocalDate day, Double uptime, int checks) {
	}

	public record ResponsePoint(Instant time, Integer avgMs, Integer maxMs, boolean allSuccessful) {
	}

	public record CheckRow(Instant checkedAt, boolean success, Integer responseTimeMs, Integer statusCode,
			String message) {
	}

	private final JdbcTemplate jdbc;
	private final Clock clock;

	StatsService(JdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Upserted for every check by the check pipeline. */
	public void recordDaily(long monitorId, Instant checkedAt, boolean success, Integer responseTimeMs) {
		jdbc.update("""
				INSERT INTO monitor_daily_stats AS s
				    (monitor_id, day, total_checks, successful_checks, response_time_sum, response_time_count)
				VALUES (?, ?, 1, ?, ?, ?)
				ON CONFLICT (monitor_id, day) DO UPDATE SET
				    total_checks = s.total_checks + 1,
				    successful_checks = s.successful_checks + EXCLUDED.successful_checks,
				    response_time_sum = s.response_time_sum + EXCLUDED.response_time_sum,
				    response_time_count = s.response_time_count + EXCLUDED.response_time_count""",
				monitorId, LocalDate.ofInstant(checkedAt, ZoneOffset.UTC), success ? 1 : 0,
				responseTimeMs == null ? 0 : responseTimeMs, responseTimeMs == null ? 0 : 1);
	}

	public Map<Long, Double> uptime24h(Collection<Long> monitorIds) {
		Map<Long, Double> result = new HashMap<>();
		if (monitorIds.isEmpty()) {
			return result;
		}
		jdbc.query("""
				SELECT monitor_id, avg(CASE WHEN success THEN 100.0 ELSE 0 END) AS uptime
				FROM check_results
				WHERE monitor_id = ANY (?) AND checked_at >= ?
				GROUP BY monitor_id""",
				rs -> {
					result.put(rs.getLong("monitor_id"), round(rs.getDouble("uptime")));
				}, monitorIds.toArray(Long[]::new), Timestamp.from(clock.instant().minusSeconds(86_400)));
		return result;
	}

	public Uptime uptime(long monitorId) {
		Instant now = clock.instant();
		Object[] last24 = jdbc.queryForObject("""
				SELECT avg(CASE WHEN success THEN 100.0 ELSE 0 END), avg(response_time_ms)
				FROM check_results WHERE monitor_id = ? AND checked_at >= ?""",
				(rs, i) -> new Object[] { rs.getObject(1), rs.getObject(2) }, monitorId,
				Timestamp.from(now.minusSeconds(86_400)));
		return new Uptime(toPercent(last24[0]), dailyUptime(monitorId, 7), dailyUptime(monitorId, 30),
				dailyUptime(monitorId, 90), last24[1] == null ? null : ((Number) last24[1]).intValue());
	}

	private Double dailyUptime(long monitorId, int days) {
		return jdbc.queryForObject("""
				SELECT 100.0 * sum(successful_checks) / nullif(sum(total_checks), 0)
				FROM monitor_daily_stats WHERE monitor_id = ? AND day > ?""",
				(rs, i) -> toPercent(rs.getObject(1)), monitorId, today().minusDays(days));
	}

	/** One bar per day for the last {@code days} days, oldest first; days without data have a null uptime. */
	public Map<Long, List<DayBar>> dailyBars(Collection<Long> monitorIds, int days) {
		Map<Long, Map<LocalDate, DayBar>> found = new HashMap<>();
		if (!monitorIds.isEmpty()) {
			jdbc.query("""
					SELECT monitor_id, day, total_checks, successful_checks
					FROM monitor_daily_stats WHERE monitor_id = ANY (?) AND day > ?""",
					rs -> {
						LocalDate day = rs.getObject("day", LocalDate.class);
						int total = rs.getInt("total_checks");
						found.computeIfAbsent(rs.getLong("monitor_id"), k -> new HashMap<>())
							.put(day, new DayBar(day, round(100.0 * rs.getInt("successful_checks") / total), total));
					}, monitorIds.toArray(Long[]::new), today().minusDays(days));
		}
		Map<Long, List<DayBar>> result = new LinkedHashMap<>();
		LocalDate first = today().minusDays(days - 1L);
		for (Long id : monitorIds) {
			Map<LocalDate, DayBar> byDay = found.getOrDefault(id, Map.of());
			List<DayBar> bars = new ArrayList<>(days);
			for (int i = 0; i < days; i++) {
				LocalDate day = first.plusDays(i);
				bars.add(byDay.getOrDefault(day, new DayBar(day, null, 0)));
			}
			result.put(id, bars);
		}
		return result;
	}

	/** Response times bucketed into at most ~300 points, so charts stay light for any window. */
	public List<ResponsePoint> responseTimes(long monitorId, int hours) {
		long bucketSeconds = Math.max(60, hours * 3600L / 300);
		Instant since = clock.instant().minusSeconds(hours * 3600L);
		return jdbc.query("""
				SELECT date_bin(make_interval(secs => ?), checked_at, TIMESTAMPTZ '2000-01-01') AS bucket,
				       avg(response_time_ms) AS avg_ms, max(response_time_ms) AS max_ms, bool_and(success) AS ok
				FROM check_results
				WHERE monitor_id = ? AND checked_at >= ?
				GROUP BY bucket ORDER BY bucket""",
				(rs, i) -> new ResponsePoint(rs.getTimestamp("bucket").toInstant(),
						rs.getObject("avg_ms") == null ? null : rs.getInt("avg_ms"),
						rs.getObject("max_ms") == null ? null : rs.getInt("max_ms"), rs.getBoolean("ok")),
				bucketSeconds, monitorId, Timestamp.from(since));
	}

	public List<CheckRow> recentChecks(long monitorId, int limit) {
		return jdbc.query("""
				SELECT checked_at, success, response_time_ms, status_code, message
				FROM check_results WHERE monitor_id = ? ORDER BY checked_at DESC LIMIT ?""",
				(rs, i) -> new CheckRow(rs.getTimestamp("checked_at").toInstant(), rs.getBoolean("success"),
						(Integer) rs.getObject("response_time_ms"), (Integer) rs.getObject("status_code"),
						rs.getString("message")),
				monitorId, limit);
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
	}

	private static Double toPercent(Object value) {
		return value == null ? null : round(((Number) value).doubleValue());
	}

	private static double round(double value) {
		return Math.round(value * 1000.0) / 1000.0;
	}
}
