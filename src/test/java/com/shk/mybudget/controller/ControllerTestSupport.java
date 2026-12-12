package com.shk.mybudget.controller;

import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.shk.mybudget.config.JacksonConfig;
import com.shk.mybudget.exception.GlobalExceptionHandler;

import tools.jackson.databind.json.JsonMapper;

/**
 * Builds a standalone {@link MockMvc} for one controller with the application's real JSON
 * settings ({@link JacksonConfig}), exception handler and {@code Pageable} support, so the
 * tests check the same JSON and Problem Details the API returns.
 */
final class ControllerTestSupport {

	private ControllerTestSupport() {
	}

	static MockMvc mockMvc(Object controller) {
		// Same as Spring Boot: the mixin writes ProblemDetail properties (e.g. "errors") at the top level.
		JsonMapper.Builder builder = JsonMapper.builder().addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
		new JacksonConfig().bigDecimalAsString().customize(builder);
		return MockMvcBuilders.standaloneSetup(controller)
				.setControllerAdvice(new GlobalExceptionHandler())
				.setMessageConverters(new JacksonJsonHttpMessageConverter(builder.build()))
				.setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
				.build();
	}
}
