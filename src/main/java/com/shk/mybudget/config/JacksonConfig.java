package com.shk.mybudget.config;

import java.math.BigDecimal;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.StreamWriteFeature;

/**
 * JSON settings for the API.
 */
@Configuration
public class JacksonConfig {

	/**
	 * Money ({@code BigDecimal}) is written as a string in plain notation (e.g. {@code "1000.0000"}),
	 * so JavaScript never turns it into a floating-point number.
	 */
	@Bean
	public JsonMapperBuilderCustomizer bigDecimalAsString() {
		return builder -> builder
				.withConfigOverride(BigDecimal.class,
						override -> override.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.STRING)))
				.enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN);
	}
}
