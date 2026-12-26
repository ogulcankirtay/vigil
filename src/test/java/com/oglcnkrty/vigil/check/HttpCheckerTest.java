package com.oglcnkrty.vigil.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.oglcnkrty.vigil.FakeHttpTarget;
import com.oglcnkrty.vigil.config.VigilProperties;
import com.oglcnkrty.vigil.monitor.MonitorType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpCheckerTest {

	private FakeHttpTarget site;
	private HttpChecker checker;

	@BeforeEach
	void setUp() throws Exception {
		site = new FakeHttpTarget();
		checker = new HttpChecker(new TargetGuard(new VigilProperties("http://localhost",
				new VigilProperties.Jwt("x".repeat(32), Duration.ofMinutes(15), Duration.ofDays(30)),
				new VigilProperties.Checks(Duration.ofSeconds(1), 100, 200, 30, 50, true, 30),
				new VigilProperties.Notifications("vigil@localhost", 6, Duration.ofSeconds(2)))));
	}

	@AfterEach
	void tearDown() {
		site.close();
	}

	@Test
	void expectedStatusIsUp() {
		CheckOutcome outcome = checker.check(target(MonitorType.HTTP, "200-299", null));
		assertThat(outcome.success()).isTrue();
		assertThat(outcome.statusCode()).isEqualTo(200);
		assertThat(outcome.responseTimeMs()).isNotNull();
	}

	@Test
	void unexpectedStatusIsDown() {
		site.respond(503, "maintenance");
		CheckOutcome outcome = checker.check(target(MonitorType.HTTP, "200-299", null));
		assertThat(outcome.success()).isFalse();
		assertThat(outcome.message()).isEqualTo("Unexpected status 503");
	}

	@Test
	void customStatusListIsHonoured() {
		site.respond(503, "maintenance");
		assertThat(checker.check(target(MonitorType.HTTP, "200,503", null)).success()).isTrue();
	}

	@Test
	void keywordMustBePresent() {
		assertThat(checker.check(target(MonitorType.KEYWORD, "200-299", "systems go")).success()).isTrue();
		CheckOutcome missing = checker.check(target(MonitorType.KEYWORD, "200-299", "checkout"));
		assertThat(missing.success()).isFalse();
		assertThat(missing.message()).contains("checkout");
	}

	@Test
	void refusedConnectionIsDown() {
		String url = site.url("/");
		site.close();
		CheckOutcome outcome = checker.check(new MonitorTarget(1, MonitorType.HTTP, url, "GET", "200-299", null,
				null, null, 60, 2000, null));
		assertThat(outcome.success()).isFalse();
	}

	private MonitorTarget target(MonitorType type, String expected, String keyword) {
		return new MonitorTarget(1, type, site.url("/health"), "GET", expected, keyword, null, null, 60, 5000, null);
	}
}
