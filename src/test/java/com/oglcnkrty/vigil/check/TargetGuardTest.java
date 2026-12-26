package com.oglcnkrty.vigil.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;

import com.oglcnkrty.vigil.check.TargetGuard.BlockedTargetException;
import com.oglcnkrty.vigil.config.VigilProperties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class TargetGuardTest {

	@ParameterizedTest
	@ValueSource(strings = { "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0",
			"100.64.0.1", "::1", "fd00::1", "fe80::1" })
	void privateAddressesAreRecognised(String ip) throws Exception {
		assertThat(TargetGuard.isPrivate(InetAddress.getByName(ip))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "1.1.1.1", "8.8.8.8", "93.184.216.34", "2606:4700:4700::1111" })
	void publicAddressesAreAllowed(String ip) throws Exception {
		assertThat(TargetGuard.isPrivate(InetAddress.getByName(ip))).isFalse();
	}

	@Test
	void blocksLoopbackWhenPrivateTargetsAreDisabled() {
		TargetGuard guard = new TargetGuard(properties(false));
		assertThatThrownBy(() -> guard.resolve("localhost")).isInstanceOf(BlockedTargetException.class);
	}

	@Test
	void allowsLoopbackOnSelfHostedInstall() throws Exception {
		assertThat(new TargetGuard(properties(true)).resolve("localhost").isLoopbackAddress()).isTrue();
	}

	private static VigilProperties properties(boolean allowPrivate) {
		return new VigilProperties("http://localhost",
				new VigilProperties.Jwt("x".repeat(32), java.time.Duration.ofMinutes(15), java.time.Duration.ofDays(30)),
				new VigilProperties.Checks(java.time.Duration.ofSeconds(1), 100, 200, 30, 50, allowPrivate, 30),
				new VigilProperties.Notifications("vigil@localhost", 6, java.time.Duration.ofSeconds(2)));
	}
}
