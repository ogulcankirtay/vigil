package com.oglcnkrty.vigil.monitor;

import java.util.ArrayList;
import java.util.List;

import com.oglcnkrty.vigil.common.BadRequestException;

/**
 * Accepted HTTP status codes, written like {@code "200-299"} or {@code "200,204,301-302"}.
 */
public final class ExpectedStatus {

	private record Range(int from, int to) {
	}

	private final List<Range> ranges;

	private ExpectedStatus(List<Range> ranges) {
		this.ranges = ranges;
	}

	public static ExpectedStatus parse(String spec) {
		if (spec == null || spec.isBlank()) {
			throw new BadRequestException("expectedStatus must not be empty");
		}
		List<Range> ranges = new ArrayList<>();
		for (String part : spec.split(",")) {
			String p = part.trim();
			try {
				int dash = p.indexOf('-');
				int from = Integer.parseInt(dash < 0 ? p : p.substring(0, dash).trim());
				int to = dash < 0 ? from : Integer.parseInt(p.substring(dash + 1).trim());
				if (from < 100 || to > 599 || from > to) {
					throw new NumberFormatException();
				}
				ranges.add(new Range(from, to));
			}
			catch (NumberFormatException e) {
				throw new BadRequestException("Invalid expectedStatus '" + spec + "', use e.g. 200-299 or 200,301");
			}
		}
		return new ExpectedStatus(List.copyOf(ranges));
	}

	public boolean matches(int statusCode) {
		return ranges.stream().anyMatch(r -> statusCode >= r.from() && statusCode <= r.to());
	}
}
