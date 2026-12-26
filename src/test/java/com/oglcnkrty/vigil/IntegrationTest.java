package com.oglcnkrty.vigil;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One Spring context and one PostgreSQL container shared by all HTTP-level tests.
 * Checks run for real, every second, against local fake servers.
 */
@SpringBootTest(properties = {
		"vigil.checks.min-interval-seconds=1",
		"vigil.checks.poll-interval=200ms",
		"vigil.notifications.poll-interval=200ms",
		"vigil.checks.allow-private-targets=true" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
abstract class IntegrationTest {

	static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	MockMvcTester mvc;

	/** Registers a fresh user and returns its access token. */
	String register() {
		String email = "user-" + UUID.randomUUID() + "@test.local";
		JsonNode tokens = json(post(null, "/api/auth/register",
				Map.of("email", email, "password", "correct-horse-battery", "displayName", "Test User"),
				HttpStatus.CREATED));
		return tokens.get("accessToken").asString();
	}

	MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request, String token) {
		if (token != null) {
			request = request.header("Authorization", "Bearer " + token);
		}
		return request.exchange();
	}

	MvcTestResult post(String token, String path, Object body, HttpStatus expected) {
		MvcTestResult result = send(mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(body)), token);
		assertThat(result).as(() -> path + " -> " + body(result)).hasStatus(expected);
		return result;
	}

	JsonNode get(String token, String path) {
		MvcTestResult result = send(mvc.get().uri(path), token);
		assertThat(result).hasStatusOk();
		return json(result);
	}

	static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
	}

	static JsonNode json(MvcTestResult result) {
		return JSON.readTree(result.getResponse().getContentAsByteArray());
	}
}
