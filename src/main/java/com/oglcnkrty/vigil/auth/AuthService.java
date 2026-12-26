package com.oglcnkrty.vigil.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import com.oglcnkrty.vigil.auth.AuthDtos.LoginRequest;
import com.oglcnkrty.vigil.auth.AuthDtos.RegisterRequest;
import com.oglcnkrty.vigil.auth.AuthDtos.TokenResponse;
import com.oglcnkrty.vigil.auth.AuthDtos.UserResponse;
import com.oglcnkrty.vigil.common.ConflictException;
import com.oglcnkrty.vigil.common.NotFoundException;
import com.oglcnkrty.vigil.config.VigilProperties;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short-lived JWT access tokens plus opaque, rotating refresh tokens.
 * Re-using a refresh token that was already rotated revokes every session of that user
 * (a stolen token can be used at most once before the theft is noticed).
 */
@Service
public class AuthService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final VigilProperties properties;
	private final Clock clock;

	AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
			JwtEncoder jwtEncoder, VigilProperties properties, Clock clock) {
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public TokenResponse register(RegisterRequest request) {
		String email = request.email().trim().toLowerCase();
		if (users.existsByEmailIgnoreCase(email)) {
			throw new ConflictException("An account with this e-mail already exists");
		}
		User user = users.save(new User(email, passwordEncoder.encode(request.password()),
				request.displayName().trim(), clock.instant()));
		return issueTokens(user);
	}

	@Transactional
	public TokenResponse login(LoginRequest request) {
		User user = users.findByEmailIgnoreCase(request.email().trim())
			.filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
			.orElseThrow(() -> new BadCredentialsException("Invalid e-mail or password"));
		return issueTokens(user);
	}

	@Transactional(noRollbackFor = BadCredentialsException.class)
	public TokenResponse refresh(String rawRefreshToken) {
		Instant now = clock.instant();
		RefreshToken token = refreshTokens.findByTokenHash(sha256(rawRefreshToken))
			.orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
		if (token.getRevokedAt() != null) {
			// Reuse of a rotated token: treat as theft and end all sessions.
			refreshTokens.revokeAllForUser(token.getUserId(), now);
			throw new BadCredentialsException("Refresh token was already used");
		}
		if (!token.isUsable(now)) {
			throw new BadCredentialsException("Refresh token expired");
		}
		token.revoke(now);
		User user = users.findById(token.getUserId()).orElseThrow(() -> new NotFoundException("User"));
		return issueTokens(user);
	}

	@Transactional
	public void logout(String rawRefreshToken) {
		refreshTokens.findByTokenHash(sha256(rawRefreshToken)).ifPresent(t -> t.revoke(clock.instant()));
	}

	@Transactional(readOnly = true)
	public UserResponse me(long userId) {
		return users.findById(userId).map(UserResponse::of).orElseThrow(() -> new NotFoundException("User"));
	}

	private TokenResponse issueTokens(User user) {
		Instant now = clock.instant();
		var ttl = properties.jwt().accessTokenTtl();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer("vigil")
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(ttl))
			.claim("email", user.getEmail())
			.build();
		String accessToken = jwtEncoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();

		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		refreshTokens.save(new RefreshToken(user.getId(), sha256(refreshToken),
				now.plus(properties.jwt().refreshTokenTtl()), now));

		return new TokenResponse(accessToken, refreshToken, ttl.toSeconds(), UserResponse.of(user));
	}

	static String sha256(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
