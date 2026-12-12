package com.shk.mybudget.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class CurrentUserTest {

	@Test
	void returnsTemporaryUserId() {
		CurrentUser currentUser = new CurrentUser();

		assertThat(currentUser.id()).isEqualTo(UUID.fromString("00000000-0000-0000-0000-000000000001"));
	}
}
