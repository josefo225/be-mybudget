package com.shk.mybudget.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.filter.CommonsRequestLoggingFilter;

/**
 * Extra logging for local development only (profile {@code local}, set by {@code bootRun}):
 * logs each request's query string and body at DEBUG (enabled in
 * {@code application-local.properties}). Never active in production, where bodies must not
 * be logged.
 */
@Configuration
@Profile("local")
public class LocalLoggingConfig {

	@Bean
	CommonsRequestLoggingFilter requestBodyLoggingFilter() {
		CommonsRequestLoggingFilter filter = new CommonsRequestLoggingFilter();
		filter.setIncludeQueryString(true);
		filter.setIncludePayload(true);
		filter.setMaxPayloadLength(10_000);
		return filter;
	}
}
