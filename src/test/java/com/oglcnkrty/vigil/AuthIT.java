package com.oglcnkrty.vigil;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

class AuthIT extends IntegrationTest {

	@Test
	void refreshTokensRotateAndReuseRevokesTheSession() {
		String email = "rotate-" + UUID.randomUUID() + "@test.local";
		JsonNode first = json(post(null, "/api/auth/register",
				Map.of("email", email, "password", "correct-horse-battery", "displayName", "R"), HttpStatus.CREATED));
		String refresh1 = first.get("refreshToken").asString();

		JsonNode second = json(post(null, "/api/auth/refresh", Map.of("refreshToken", refresh1), HttpStatus.OK));
		String refresh2 = second.get("refreshToken").asString();
		assertThat(get(second.get("accessToken").asString(), "/api/me").get("email").asString()).isEqualTo(email);

		// replaying the rotated token looks like theft: it fails and kills the newer token too
		post(null, "/api/auth/refresh", Map.of("refreshToken", refresh1), HttpStatus.UNAUTHORIZED);
		post(null, "/api/auth/refresh", Map.of("refreshToken", refresh2), HttpStatus.UNAUTHORIZED);
	}

	@Test
	void wrongPasswordIsRejected() {
		String email = "login-" + UUID.randomUUID() + "@test.local";
		post(null, "/api/auth/register", Map.of("email", email, "password", "correct-horse-battery",
				"displayName", "L"), HttpStatus.CREATED);
		post(null, "/api/auth/login", Map.of("email", email, "password", "wrong-password"), HttpStatus.UNAUTHORIZED);
		post(null, "/api/auth/login", Map.of("email", email, "password", "correct-horse-battery"), HttpStatus.OK);
		post(null, "/api/auth/register", Map.of("email", email, "password", "correct-horse-battery",
				"displayName", "L"), HttpStatus.CONFLICT);
	}
}
