package com.shk.mybudget.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.request.ConfigurationUpdateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.service.ConfigurationService;

class ConfigurationControllerTest {

	private static final ConfigurationResponse RESPONSE = new ConfigurationResponse("baseCurrency", "USD",
			"Main currency", 0);

	private ConfigurationService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(ConfigurationService.class);
		mockMvc = ControllerTestSupport.mockMvc(new ConfigurationController(service));
	}

	@Test
	void listReturnsPlainArray() throws Exception {
		when(service.list()).thenReturn(List.of(RESPONSE));

		mockMvc.perform(get("/api/v1/configuration"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("baseCurrency"))
				.andExpect(jsonPath("$[0].value").value("USD"))
				.andExpect(jsonPath("$[0].description").value("Main currency"))
				.andExpect(jsonPath("$[0].version").value(0));
	}

	@Test
	void createReturns201() throws Exception {
		when(service.create(new ConfigurationCreateRequest("baseCurrency", "USD", "Main currency")))
				.thenReturn(RESPONSE);

		mockMvc.perform(post("/api/v1/configuration").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"baseCurrency\",\"value\":\"USD\",\"description\":\"Main currency\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("baseCurrency"))
				.andExpect(jsonPath("$.value").value("USD"))
				.andExpect(jsonPath("$.description").value("Main currency"));
	}

	@Test
	void createWithoutDescriptionPassesNull() throws Exception {
		when(service.create(new ConfigurationCreateRequest("baseCurrency", "USD", null))).thenReturn(RESPONSE);

		mockMvc.perform(post("/api/v1/configuration").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"baseCurrency\",\"value\":\"USD\"}"))
				.andExpect(status().isCreated());

		verify(service).create(new ConfigurationCreateRequest("baseCurrency", "USD", null));
	}

	@Test
	void createWithTooLongDescriptionReturns400() throws Exception {
		mockMvc.perform(post("/api/v1/configuration").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"baseCurrency\",\"value\":\"USD\",\"description\":\"" + "a".repeat(256) + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.description.code").value("Size"))
				.andExpect(jsonPath("$.errors.description.args.max").value(255));
		verify(service, never()).create(any());
	}

	@Test
	void createWithBlankValueReturns400WithErrors() throws Exception {
		mockMvc.perform(post("/api/v1/configuration").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"baseCurrency\",\"value\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.validation"))
				.andExpect(jsonPath("$.errors.value.code").value("NotBlank"));
		verify(service, never()).create(any());
	}

	@Test
	void updateReturnsTheSetting() throws Exception {
		when(service.update("amountDecimals", new ConfigurationUpdateRequest("2", null, 1L)))
				.thenReturn(new ConfigurationResponse("amountDecimals", "2", null, 2));

		mockMvc.perform(put("/api/v1/configuration/amountDecimals").contentType(MediaType.APPLICATION_JSON)
				.content("{\"value\":\"2\",\"version\":1}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.value").value("2"))
				.andExpect(jsonPath("$.version").value(2));
	}

	@Test
	void updateWithoutVersionReturns400() throws Exception {
		mockMvc.perform(put("/api/v1/configuration/amountDecimals").contentType(MediaType.APPLICATION_JSON)
				.content("{\"value\":\"2\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));
		verify(service, never()).update(any(), any());
	}

	@Test
	void createAlreadySetReturns422() throws Exception {
		when(service.create(any())).thenThrow(new BusinessRuleException("configuration.alreadySet",
				"The setting is already set and can't be changed: baseCurrency", Map.of("name", "baseCurrency")));

		mockMvc.perform(post("/api/v1/configuration").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"baseCurrency\",\"value\":\"EUR\"}"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("configuration.alreadySet"))
				.andExpect(jsonPath("$.args.name").value("baseCurrency"));
	}
}
