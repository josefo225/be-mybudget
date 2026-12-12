package com.shk.mybudget.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.shk.mybudget.dto.CurrencyResponse;
import com.shk.mybudget.service.CurrencyService;

class CurrencyControllerTest {

	@Test
	void listReturnsCurrencies() throws Exception {
		CurrencyService service = mock(CurrencyService.class);
		when(service.list()).thenReturn(List.of(new CurrencyResponse("USD", "US dollar", "$")));
		MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new CurrencyController(service)).build();

		mockMvc.perform(get("/api/v1/currencies"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("USD"))
				.andExpect(jsonPath("$[0].name").value("US dollar"))
				.andExpect(jsonPath("$[0].symbol").value("$"));
	}
}
