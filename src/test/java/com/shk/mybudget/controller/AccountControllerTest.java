package com.shk.mybudget.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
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
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountGroupBy;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountGroupResponse;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.CurrencyRateResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.GroupedAccountResponse;
import com.shk.mybudget.entity.AccountType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.AccountService;

class AccountControllerTest {

	private static final AccountResponse RESPONSE = new AccountResponse(1L, "Savings",
			new CurrencyResponse("USD", "US dollar", "$"), AccountType.BANK,
			"Bank A", true, 0, new BigDecimal("100.50"));

	private AccountService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(AccountService.class);
		mockMvc = ControllerTestSupport.mockMvc(new AccountController(service));
	}

	@Test
	void listDefaultsToAllAccountsIncludingProjectedSortedByName() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("name"));
		when(service.list(null, null, true, expected)).thenReturn(new PageImpl<>(List.of(RESPONSE), expected, 1));

		mockMvc.perform(get("/api/v1/accounts"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(1))
				.andExpect(jsonPath("$.content[0].balance").value("100.50"))
				.andExpect(jsonPath("$.page.totalElements").value(1));
	}

	@Test
	void listPassesFilters() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("name"));
		when(service.list(false, "sav", false, expected)).thenReturn(new PageImpl<>(List.of(), expected, 0));

		mockMvc.perform(get("/api/v1/accounts").param("active", "false").param("name", "sav")
				.param("includeProjected", "false"))
				.andExpect(status().isOk());

		verify(service).list(false, "sav", false, expected);
	}

	@Test
	void getReturnsAccount() throws Exception {
		when(service.get(1L, false)).thenReturn(RESPONSE);

		mockMvc.perform(get("/api/v1/accounts/1").param("includeProjected", "false"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currency.code").value("USD"))
				.andExpect(jsonPath("$.currency.symbol").value("$"))
				.andExpect(jsonPath("$.accountType").value("BANK"));
	}

	@Test
	void groupsReturnsAListWithMoneyAsStringsAndNulls() throws Exception {
		GroupedAccountResponse account = new GroupedAccountResponse(2L, "Pounds",
				new CurrencyResponse("GBP", "Pound sterling", "£"), AccountType.BANK, null, true, 0,
				new BigDecimal("300.00"), null);
		AccountGroupResponse group = new AccountGroupResponse(null, null, null, new BigDecimal("672000.00"), true,
				List.of(new CurrencyRateResponse("EUR", new BigDecimal("560.000000"))), List.of(account));
		when(service.groups(AccountGroupBy.BANK, null, true)).thenReturn(List.of(group));

		mockMvc.perform(get("/api/v1/accounts/groups").param("by", "BANK"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].bank").value(nullValue()))
				.andExpect(jsonPath("$[0].total").value(nullValue()))
				.andExpect(jsonPath("$[0].baseTotal").value("672000.00"))
				.andExpect(jsonPath("$[0].baseTotalIncomplete").value(true))
				.andExpect(jsonPath("$[0].rates[0].currencyCode").value("EUR"))
				.andExpect(jsonPath("$[0].rates[0].rate").value("560.000000"))
				.andExpect(jsonPath("$[0].accounts[0].balance").value("300.00"))
				.andExpect(jsonPath("$[0].accounts[0].baseBalance").value(nullValue()));
	}

	@Test
	void groupsPassesFilters() throws Exception {
		when(service.groups(AccountGroupBy.CURRENCY, false, false)).thenReturn(List.of());

		mockMvc.perform(get("/api/v1/accounts/groups").param("by", "CURRENCY").param("active", "false")
				.param("includeProjected", "false"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void groupsWithoutOrWithAnUnknownGroupingReturns400() throws Exception {
		mockMvc.perform(get("/api/v1/accounts/groups"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(get("/api/v1/accounts/groups").param("by", "TYPE"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		verify(service, never()).groups(any(), any(), anyBoolean());
	}

	@Test
	void createReturns201() throws Exception {
		AccountCreateRequest request = new AccountCreateRequest("Savings", "USD", AccountType.BANK, "Bank A");
		when(service.create(request)).thenReturn(RESPONSE);

		mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Savings", "currencyCode": "USD", "accountType": "BANK", "bank": "Bank A"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(1));
	}

	@Test
	void createWithInvalidBodyReturns400() throws Exception {
		mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "", "currencyCode": "US", "accountType": null}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.validation"))
				.andExpect(jsonPath("$.errors.name.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.currencyCode.code").value("Size"))
				.andExpect(jsonPath("$.errors.currencyCode.args.min").value(3))
				.andExpect(jsonPath("$.errors.accountType.code").value("NotNull"));

		verify(service, never()).create(any());
	}

	@Test
	void getUnknownAccountReturns404ProblemDetail() throws Exception {
		when(service.get(9L, true)).thenThrow(new ResourceNotFoundException("Account", 9L));

		mockMvc.perform(get("/api/v1/accounts/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Account with id 9 was not found"))
				.andExpect(jsonPath("$.code").value("account.notFound"))
				.andExpect(jsonPath("$.args.id").value(9));
	}

	@Test
	void updateReturnsAccount() throws Exception {
		AccountUpdateRequest request = new AccountUpdateRequest("Savings", AccountType.BANK, null, 0L);
		when(service.update(1L, request)).thenReturn(RESPONSE);

		mockMvc.perform(put("/api/v1/accounts/1").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Savings", "accountType": "BANK", "version": 0}
						"""))
				.andExpect(status().isOk());

		verify(service).update(1L, request);
	}

	@Test
	void updateWithoutVersionReturns400() throws Exception {
		mockMvc.perform(put("/api/v1/accounts/1").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Savings", "accountType": "BANK"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.version.message").value("must not be null"));

		verify(service, never()).update(eq(1L), any());
	}

	@Test
	void changeActiveReturnsAccount() throws Exception {
		AccountActiveRequest request = new AccountActiveRequest(false, 0L);
		when(service.changeActive(1L, request)).thenReturn(RESPONSE);

		mockMvc.perform(patch("/api/v1/accounts/1/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"active": false, "version": 0}
						"""))
				.andExpect(status().isOk());

		verify(service).changeActive(1L, request);
	}

	@Test
	void changeActiveWithoutActiveReturns400() throws Exception {
		mockMvc.perform(patch("/api/v1/accounts/1/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"version": 0}
						"""))
				.andExpect(status().isBadRequest());

		verify(service, never()).changeActive(eq(1L), any());
	}
}
