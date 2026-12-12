package com.shk.mybudget.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application settings under the {@code mybudget.*} prefix.
 *
 * @param defaultBaseCurrency ISO 4217 code used when a user has not configured one
 * @param category            category tree settings
 * @param cors                allowed origins for the web and Capacitor clients
 */
@ConfigurationProperties("mybudget")
public record MybudgetProperties(String defaultBaseCurrency, Category category, Cors cors) {

	/**
	 * @param maxDepth maximum levels of the category tree (a root is level 1)
	 */
	public record Category(int maxDepth) {
	}

	public record Cors(List<String> allowedOrigins) {
	}
}
