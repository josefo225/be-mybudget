package com.shk.mybudget.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class JpaAuditingConfigTest {

	@Test
	void auditorIsTheCurrentUserId() {
		UUID userId = UUID.randomUUID();
		CurrentUser currentUser = mock(CurrentUser.class);
		when(currentUser.id()).thenReturn(userId);

		assertThat(new JpaAuditingConfig().auditorAware(currentUser).getCurrentAuditor())
				.contains(userId.toString());
	}
}
