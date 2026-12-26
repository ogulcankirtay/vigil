package com.oglcnkrty.vigil.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.oglcnkrty.vigil.common.BadRequestException;
import org.junit.jupiter.api.Test;

class ExpectedStatusTest {

	@Test
	void parsesRangesAndSingleCodes() {
		ExpectedStatus status = ExpectedStatus.parse("200-299, 301,404");
		assertThat(status.matches(200)).isTrue();
		assertThat(status.matches(299)).isTrue();
		assertThat(status.matches(301)).isTrue();
		assertThat(status.matches(404)).isTrue();
		assertThat(status.matches(302)).isFalse();
		assertThat(status.matches(500)).isFalse();
	}

	@Test
	void rejectsNonsense() {
		assertThatThrownBy(() -> ExpectedStatus.parse("abc")).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> ExpectedStatus.parse("300-200")).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> ExpectedStatus.parse("99")).isInstanceOf(BadRequestException.class);
	}
}
