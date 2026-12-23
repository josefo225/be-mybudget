package com.shk.mybudget.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.response.CategoryExpensesResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.ExpensesByCategoryResponse;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.ReportService;

class ReportControllerTest {

	private static final String URL = "/api/v1/reports/expenses-by-category";
	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	private ReportService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(ReportService.class);
		mockMvc = ControllerTestSupport.mockMvc(new ReportController(service));
	}

	@Test
	void defaultsToTheOpenAccountsWithoutProjected() throws Exception {
		when(service.expensesByCategory(FROM, TO, null, false, false)).thenReturn(new ExpensesByCategoryResponse(FROM, TO,
				new CurrencyResponse("CRC", "Colón", "₡"), new BigDecimal("75.00"), null,
				List.of(new CategoryExpensesResponse(1L, "Food", true, new BigDecimal("75.00"), List.of(
						new CategoryExpensesResponse(2L, "Out", true, new BigDecimal("25.00"), List.of()))))));

		mockMvc.perform(get(URL).param("dateFrom", "2026-12-01").param("dateTo", "2026-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dateFrom").value("2026-12-01"))
				.andExpect(jsonPath("$.currency.code").value("CRC"))
				.andExpect(jsonPath("$.total").value("75.00"))
				.andExpect(jsonPath("$.uncategorized").isEmpty())
				.andExpect(jsonPath("$.categories[0].children[0].name").value("Out"))
				.andExpect(jsonPath("$.categories[0].children[0].spent").value("25.00"));
	}

	@Test
	void passesTheOptionalFilters() throws Exception {
		mockMvc.perform(get(URL).param("dateFrom", "2026-12-01").param("dateTo", "2026-12-31")
				.param("accountId", "8").param("includeProjected", "true").param("includeInactive", "true"))
				.andExpect(status().isOk());

		verify(service).expensesByCategory(FROM, TO, 8L, true, true);
	}

	@Test
	void missingOrInvalidDatesReturn400() throws Exception {
		mockMvc.perform(get(URL).param("dateFrom", "2026-12-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(get(URL).param("dateFrom", "december").param("dateTo", "2026-12-31"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));

		verifyNoInteractions(service);
	}

	@Test
	void unknownAccountReturns404() throws Exception {
		when(service.expensesByCategory(FROM, TO, 9L, false, false)).thenThrow(new ResourceNotFoundException("Account", 9L));

		mockMvc.perform(get(URL).param("dateFrom", "2026-12-01").param("dateTo", "2026-12-31")
				.param("accountId", "9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("account.notFound"));
	}
}
