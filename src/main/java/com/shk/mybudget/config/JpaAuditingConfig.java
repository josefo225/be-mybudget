package com.shk.mybudget.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Fills the audit columns ({@code created_at}, {@code updated_at}, {@code updated_by}) of
 * entities that use {@code AuditingEntityListener}.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {

	/** The user written to {@code updated_by}: the current user's id. */
	@Bean
	AuditorAware<String> auditorAware(CurrentUser currentUser) {
		return () -> Optional.of(currentUser.id().toString());
	}
}
