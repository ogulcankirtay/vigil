package com.oglcnkrty.vigil.common;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Access tokens carry the user id as their subject.
 */
public final class CurrentUser {

	private CurrentUser() {
	}

	public static long id(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
