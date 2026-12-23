package com.shk.mybudget.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.BudgetActiveRequest;
import com.shk.mybudget.dto.request.BudgetCategoryRequest;
import com.shk.mybudget.dto.request.BudgetCreateRequest;
import com.shk.mybudget.dto.request.BudgetUpdateRequest;
import com.shk.mybudget.dto.response.BudgetBalanceResponse;
import com.shk.mybudget.dto.response.BudgetCategoryProgressResponse;
import com.shk.mybudget.dto.response.BudgetCategoryResponse;
import com.shk.mybudget.dto.response.BudgetProgressResponse;
import com.shk.mybudget.dto.response.BudgetResponse;
import com.shk.mybudget.dto.response.BudgetStatus;
import com.shk.mybudget.dto.response.BudgetTotalResponse;
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.BudgetPeriod;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.BudgetService;

class BudgetControllerTest {

	private static final CategorySummaryResponse FOOD = new CategorySummaryResponse(5L, "Food");
	private static final CurrencyResponse USD = new CurrencyResponse("USD", "Dollar", "$");
	private static final BudgetResponse RESPONSE = new BudgetResponse(1L, "Home", BudgetPeriod.MONTHLY, true, 0,
			new BigDecimal("0.00"), new BigDecimal("500.00"), new BigDecimal("-500.00"),
			List.of(new BudgetCategoryResponse(FOOD, "Home > Food", TransactionType.OUTFLOW, USD, new BigDecimal("1.0000"),
					new BigDecimal("500.000000"), new BigDecimal("500.00"))));
	private static final List<BudgetCategoryRequest> CATEGORIES = List
			.of(new BudgetCategoryRequest(5L, TransactionType.OUTFLOW, "USD", BigDecimal.ONE, new BigDecimal("500")));

	private BudgetService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(BudgetService.class);
		mockMvc = ControllerTestSupport.mockMvc(new BudgetController(service));
	}

	@Test
	void listDefaultsToAllBudgetsSortedByName() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("name"));
		when(service.list(null, null, expected)).thenReturn(new PageImpl<>(List.of(RESPONSE), expected, 1));

		mockMvc.perform(get("/api/v1/budgets"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].totalOutflow").value("500.00"))
				.andExpect(jsonPath("$.page.totalElements").value(1));
	}

	@Test
	void listPassesFilters() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("name"));
		when(service.list(false, "ho", expected)).thenReturn(new PageImpl<>(List.of(), expected, 0));

		mockMvc.perform(get("/api/v1/budgets").param("active", "false").param("name", "ho"))
				.andExpect(status().isOk());

		verify(service).list(false, "ho", expected);
	}

	@Test
	void getReturnsBudgetWithCategories() throws Exception {
		when(service.get(1L)).thenReturn(RESPONSE);

		mockMvc.perform(get("/api/v1/budgets/1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.period").value("MONTHLY"))
				.andExpect(jsonPath("$.categories[0].category.name").value("Food"))
				.andExpect(jsonPath("$.categories[0].type").value("OUTFLOW"))
				.andExpect(jsonPath("$.categories[0].fullName").value("Home > Food"))
				.andExpect(jsonPath("$.categories[0].currency.code").value("USD"))
				.andExpect(jsonPath("$.categories[0].amount").value("1.0000"))
				.andExpect(jsonPath("$.categories[0].exchangeRate").value("500.000000"))
				.andExpect(jsonPath("$.categories[0].baseAmount").value("500.00"));
	}

	@Test
	void getUnknownBudgetReturns404() throws Exception {
		when(service.get(9L)).thenThrow(new ResourceNotFoundException("Budget", 9L));

		mockMvc.perform(get("/api/v1/budgets/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("budget.notFound"))
				.andExpect(jsonPath("$.args.id").value(9));
	}

	@Test
	void progressLeavesOutProjectedByDefault() throws Exception {
		LocalDate start = LocalDate.of(2026, 12, 15);
		BudgetProgressResponse progress = new BudgetProgressResponse(1L, "Home", BudgetPeriod.MONTHLY, start,
				LocalDate.of(2027, 1, 14), null,
				new BudgetTotalResponse(new BigDecimal("500.00"), new BigDecimal("520.00"), new BigDecimal("-20.00"),
						BudgetStatus.OVER),
				new BudgetBalanceResponse(new BigDecimal("-500.00"), new BigDecimal("-520.00")),
				List.of(new BudgetCategoryProgressResponse(FOOD, "Home > Food", TransactionType.OUTFLOW, USD, new BigDecimal("1.00"),
						new BigDecimal("500.00"), new BigDecimal("520.00"), new BigDecimal("-20.00"), BudgetStatus.OVER)));
		when(service.progress(1L, start, false)).thenReturn(progress);

		mockMvc.perform(get("/api/v1/budgets/1/progress").param("startDate", "2026-12-15"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.endDate").value("2027-01-14"))
				.andExpect(jsonPath("$.inflow").isEmpty())
				.andExpect(jsonPath("$.outflow.remaining").value("-20.00"))
				.andExpect(jsonPath("$.balance.actual").value("-520.00"))
				.andExpect(jsonPath("$.categories[0].actual").value("520.00"))
				.andExpect(jsonPath("$.categories[0].status").value("OVER"));
	}

	@Test
	void progressPassesIncludeProjected() throws Exception {
		mockMvc.perform(get("/api/v1/budgets/1/progress").param("startDate", "2026-12-15")
				.param("includeProjected", "true"))
				.andExpect(status().isOk());

		verify(service).progress(1L, LocalDate.of(2026, 12, 15), true);
	}

	@Test
	void progressWithoutOrWithAnInvalidStartDateReturns400() throws Exception {
		mockMvc.perform(get("/api/v1/budgets/1/progress"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(get("/api/v1/budgets/1/progress").param("startDate", "december"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));

		verify(service, never()).progress(any(), any(), anyBoolean());
	}

	@Test
	void createReturns201() throws Exception {
		when(service.create(new BudgetCreateRequest("Home", BudgetPeriod.MONTHLY, CATEGORIES))).thenReturn(RESPONSE);

		mockMvc.perform(post("/api/v1/budgets").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Home", "period": "MONTHLY",
						 "categories": [{"categoryId": 5, "type": "OUTFLOW", "currencyCode": "USD", "amount": "1",
						                 "exchangeRate": "500"}]}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(1));
	}

	@Test
	void createWithInvalidFieldsReturns400() throws Exception {
		mockMvc.perform(post("/api/v1/budgets").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "", "categories": []}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.period.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.categories.code").value("NotEmpty"));

		verify(service, never()).create(any());
	}

	@Test
	void createWithInvalidCategoriesReturns400WithTheirPosition() throws Exception {
		mockMvc.perform(post("/api/v1/budgets").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Home", "period": "MONTHLY",
						 "categories": [{"categoryId": 5, "type": "INFLOW", "currencyCode": "DOLLARS",
						                 "amount": "0", "exchangeRate": "0"}, {"amount": "1.23456"}, null]}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['categories[0].amount'].code").value("Positive"))
				.andExpect(jsonPath("$.errors['categories[0].currencyCode'].code").value("Size"))
				.andExpect(jsonPath("$.errors['categories[0].exchangeRate'].code").value("Positive"))
				.andExpect(jsonPath("$.errors['categories[1].currencyCode'].code").value("NotBlank"))
				.andExpect(jsonPath("$.errors['categories[1].categoryId'].code").value("NotNull"))
				.andExpect(jsonPath("$.errors['categories[1].type'].code").value("NotNull"))
				.andExpect(jsonPath("$.errors['categories[1].amount'].code").value("Digits"))
				.andExpect(jsonPath("$.errors['categories[2]'].code").value("NotNull"));

		verify(service, never()).create(any());
	}

	@Test
	void updateReturnsBudget() throws Exception {
		BudgetUpdateRequest request = new BudgetUpdateRequest("Home", BudgetPeriod.MONTHLY, CATEGORIES, 0L);
		when(service.update(1L, request)).thenReturn(RESPONSE);

		mockMvc.perform(put("/api/v1/budgets/1").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Home", "period": "MONTHLY",
						 "categories": [{"categoryId": 5, "type": "OUTFLOW", "currencyCode": "USD", "amount": "1",
						                 "exchangeRate": "500"}],
						 "version": 0}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(1));
	}

	@Test
	void updateWithoutVersionReturns400() throws Exception {
		mockMvc.perform(put("/api/v1/budgets/1").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Home", "period": "MONTHLY",
						 "categories": [{"categoryId": 5, "type": "OUTFLOW", "currencyCode": "USD", "amount": "1",
						                 "exchangeRate": "500"}]}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));

		verify(service, never()).update(any(), any());
	}

	@Test
	void changeActiveReturnsBudget() throws Exception {
		when(service.changeActive(1L, new BudgetActiveRequest(false, 0L))).thenReturn(RESPONSE);

		mockMvc.perform(patch("/api/v1/budgets/1/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"active": false, "version": 0}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(1));
	}
}
