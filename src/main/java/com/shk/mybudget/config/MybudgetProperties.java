package com.shk.mybudget.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application settings under the {@code mybudget.*} prefix.
 *
 * @param defaultBaseCurrency ISO 4217 code used when a user has not configured one
 * @param cors                allowed origins for the web and Capacitor clients
 */
@ConfigurationProperties("mybudget")
public record MybudgetProperties(String defaultBaseCurrency, Cors cors) {

	public record Cors(List<String> allowedOrigins) {
	}
}
