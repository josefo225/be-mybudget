package com.shk.mybudget.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class JacksonConfigTest {

	record Money(BigDecimal amount, long version) {
	}

	@Test
	void bigDecimalIsWrittenAsPlainStringAndOtherNumbersStayNumbers() {
		JsonMapper.Builder builder = JsonMapper.builder();
		new JacksonConfig().bigDecimalAsString().customize(builder);

		String json = builder.build().writeValueAsString(new Money(new BigDecimal("1E+3"), 2));

		assertThat(json).isEqualTo("{\"amount\":\"1000\",\"version\":2}");
	}
}
