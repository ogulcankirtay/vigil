package com.oglcnkrty.vigil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/**
 * End to end: a monitored site goes down and comes back; the monitor changes state,
 * an incident is opened and resolved, and webhook alerts are delivered for both.
 */
class MonitoringFlowIT extends IntegrationTest {

	private FakeHttpTarget site;
	private FakeHttpTarget webhook;

	@BeforeEach
	void startServers() throws Exception {
		site = new FakeHttpTarget();
		webhook = new FakeHttpTarget();
	}

	@AfterEach
	void stopServers() {
		site.close();
		webhook.close();
	}

	@Test
	void outageIsDetectedAlertedAndResolved() {
		String token = register();
		long channelId = json(post(token, "/api/channels",
				Map.of("type", "WEBHOOK", "name", "Test hook", "target", webhook.url("/hook")), HttpStatus.CREATED))
			.get("id").asLong();
		long monitorId = json(post(token, "/api/monitors", Map.of(
				"name", "Shop", "type", "HTTP", "url", site.url("/health"), "intervalSeconds", 1,
				"timeoutMs", 900, "failureThreshold", 2, "channelIds", List.of(channelId)), HttpStatus.CREATED))
			.get("id").asLong();

		awaitStatus(token, monitorId, "UP");
		assertThat(webhook.received()).isEmpty(); // PENDING -> UP is not worth an alert

		site.respond(500, "boom");
		awaitStatus(token, monitorId, "DOWN");
		JsonNode incidents = get(token, "/api/monitors/" + monitorId + "/incidents");
		assertThat(incidents).hasSize(1);
		assertThat(incidents.get(0).get("cause").asString()).isEqualTo("Unexpected status 500");
		assertThat(incidents.get(0).has("resolvedAt")).isFalse();
		await().atMost(Duration.ofSeconds(10))
			.untilAsserted(() -> assertThat(webhook.received()).anyMatch(b -> b.contains("\"event\":\"DOWN\"")));

		site.respond(200, "ok again");
		awaitStatus(token, monitorId, "UP");
		await().atMost(Duration.ofSeconds(10))
			.untilAsserted(() -> assertThat(webhook.received()).anyMatch(b -> b.contains("\"event\":\"UP\"")));
		JsonNode resolved = get(token, "/api/monitors/" + monitorId + "/incidents").get(0);
		assertThat(resolved.has("resolvedAt")).isTrue();
		assertThat(webhook.received().stream().filter(b -> b.contains("\"event\":\"DOWN\""))).hasSize(1);

		JsonNode uptime = get(token, "/api/monitors/" + monitorId + "/uptime");
		assertThat(uptime.get("last24h").asDouble()).isBetween(1.0, 99.99);
		assertThat(get(token, "/api/monitors/" + monitorId + "/checks")).isNotEmpty();
		assertThat(get(token, "/api/monitors/" + monitorId + "/response-times?hours=1")).isNotEmpty();
	}

	@Test
	void heartbeatMonitorFollowsPings() {
		String token = register();
		JsonNode monitor = json(post(token, "/api/monitors",
				Map.of("name", "Nightly backup", "type", "HEARTBEAT", "intervalSeconds", 2, "timeoutMs", 1000,
						"failureThreshold", 1), HttpStatus.CREATED));
		long id = monitor.get("id").asLong();
		String pingPath = monitor.get("heartbeatUrl").asString().replaceFirst("^https?://[^/]+", "");

		awaitStatus(token, id, "DOWN"); // no ping within the first interval

		assertThat(send(mvc.get().uri(pingPath), null)).hasStatusOk();
		awaitStatus(token, id, "UP");
	}

	@Test
	void publicStatusPageShowsHealthButNoTargets() throws Exception {
		String token = register();
		long monitorId = json(post(token, "/api/monitors", Map.of("name", "API", "type", "HTTP",
				"url", site.url("/secret-internal-path"), "intervalSeconds", 1, "timeoutMs", 900), HttpStatus.CREATED))
			.get("id").asLong();
		awaitStatus(token, monitorId, "UP");
		String slug = "acme-" + System.nanoTime();
		post(token, "/api/status-pages",
				Map.of("slug", slug, "title", "Acme status", "monitorIds", List.of(monitorId)), HttpStatus.CREATED);

		var result = send(mvc.get().uri("/api/public/status-pages/" + slug), null);
		assertThat(result).hasStatusOk();
		String body = result.getResponse().getContentAsString();
		JsonNode page = json(result);
		assertThat(page.get("overallStatus").asString()).isEqualTo("OPERATIONAL");
		assertThat(page.get("monitors").get(0).get("days")).hasSize(90);
		assertThat(body).doesNotContain("secret-internal-path").doesNotContain("127.0.0.1");
	}

	@Test
	void usersCannotSeeEachOthersMonitors() {
		String alice = register();
		String bob = register();
		long id = json(post(alice, "/api/monitors", Map.of("name", "Private", "type", "TCP", "host", "127.0.0.1",
				"port", site.port(), "intervalSeconds", 60), HttpStatus.CREATED)).get("id").asLong();
		assertThat(send(mvc.get().uri("/api/monitors/" + id), bob)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(bob, "/api/monitors")).isEmpty();
		assertThat(send(mvc.get().uri("/api/monitors"), null)).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void invalidMonitorIsRejected() {
		String token = register();
		post(token, "/api/monitors", Map.of("name", "x", "type", "HTTP", "url", "ftp://example.com",
				"intervalSeconds", 60), HttpStatus.BAD_REQUEST);
		post(token, "/api/monitors", Map.of("name", "x", "type", "KEYWORD", "url", "https://example.com",
				"intervalSeconds", 60), HttpStatus.BAD_REQUEST);
	}

	private void awaitStatus(String token, long monitorId, String status) {
		await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(200))
			.untilAsserted(() -> assertThat(get(token, "/api/monitors/" + monitorId).get("status").asString())
				.isEqualTo(status));
	}
}
