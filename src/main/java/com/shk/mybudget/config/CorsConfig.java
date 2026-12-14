package com.shk.mybudget.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Allows the web app and the Capacitor (iOS/Android) shells to call the API.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

	private final MybudgetProperties properties;

	public CorsConfig(MybudgetProperties properties) {
		this.properties = properties;
	}

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
				.allowedOrigins(properties.cors().allowedOrigins().toArray(String[]::new))
				.allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
				.allowedHeaders("*")
				// Lets the browser app read the request id, to show it with an error.
				.exposedHeaders(RequestLoggingFilter.REQUEST_ID_HEADER)
				.maxAge(3600);
	}
}
