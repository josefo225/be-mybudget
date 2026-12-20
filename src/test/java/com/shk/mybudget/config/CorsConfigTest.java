package com.shk.mybudget.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class CorsConfigTest {

	private final CorsConfigurationSource source = new CorsConfig().corsConfigurationSource(new MybudgetProperties(null,
			new MybudgetProperties.Cors(List.of("http://localhost:5173", "capacitor://localhost"))));

	@Test
	void apiAllowsTheConfiguredOrigins() {
		CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/accounts"));

		assertThat(cors).isNotNull();
		assertThat(cors.getAllowedOrigins()).containsExactly("http://localhost:5173", "capacitor://localhost");
		assertThat(cors.getAllowedMethods()).containsExactly("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
		assertThat(cors.getAllowedHeaders()).containsExactly("*");
		assertThat(cors.getExposedHeaders()).containsExactly("X-Request-Id");
		assertThat(cors.getAllowCredentials()).isNull();
		assertThat(cors.getMaxAge()).isEqualTo(3600);
	}

	@Test
	void otherPathsHaveNoCors() {
		assertThat(source.getCorsConfiguration(new MockHttpServletRequest("GET", "/v3/api-docs"))).isNull();
	}
}
