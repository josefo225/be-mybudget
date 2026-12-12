package com.shk.mybudget.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CategoryRequestsTest {

	@Test
	void blankDescriptionBecomesNull() {
		assertThat(new CategoryCreateRequest("Food", "  ", null).description()).isNull();
		assertThat(new CategoryUpdateRequest("Food", "", null, 0L).description()).isNull();
	}

	@Test
	void descriptionWithTextIsKept() {
		assertThat(new CategoryCreateRequest("Food", "Meals", null).description()).isEqualTo("Meals");
		assertThat(new CategoryUpdateRequest("Food", "Meals", null, 0L).description()).isEqualTo("Meals");
	}
}
