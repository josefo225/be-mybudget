package com.shk.mybudget.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

class CorsConfigTest {

	@Test
	void registersApiMappingWithConfiguredOrigins() {
		MybudgetProperties properties = mock(MybudgetProperties.class);
		MybudgetProperties.Cors cors = mock(MybudgetProperties.Cors.class);
		when(properties.cors()).thenReturn(cors);
		when(cors.allowedOrigins()).thenReturn(List.of("http://localhost:5173", "capacitor://localhost"));

		CorsRegistry registry = mock(CorsRegistry.class);
		CorsRegistration registration = mock(CorsRegistration.class, Answers.RETURNS_SELF);
		when(registry.addMapping("/api/**")).thenReturn(registration);

		new CorsConfig(properties).addCorsMappings(registry);

		verify(registry).addMapping("/api/**");
		verify(registration).allowedOrigins("http://localhost:5173", "capacitor://localhost");
		verify(registration).allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
		verify(registration).allowedHeaders("*");
		verify(registration).exposedHeaders("X-Request-Id");
		verify(registration).maxAge(3600);
	}
}
