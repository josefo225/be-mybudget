package com.shk.mybudget.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConfigurationRequestsTest {

	@Test
	void blankDescriptionBecomesNull() {
		assertThat(new ConfigurationCreateRequest("baseCurrency", "USD", "  ").description()).isNull();
		assertThat(new ConfigurationCreateRequest("baseCurrency", "USD", "").description()).isNull();
		assertThat(new ConfigurationUpdateRequest("2", " ", 0L).description()).isNull();
	}

	@Test
	void descriptionWithTextIsKept() {
		assertThat(new ConfigurationCreateRequest("baseCurrency", "USD", "Main currency").description())
				.isEqualTo("Main currency");
	}
}
