package com.shk.mybudget.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.RecurringTransactionActiveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionCreateRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSaveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSkipRequest;
import com.shk.mybudget.dto.request.RecurringTransactionUpdateRequest;
import com.shk.mybudget.dto.response.AccountSummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.RecurringTransactionResponse;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.RecurringTransactionService;

class RecurringTransactionControllerTest {

	private static final String PATH = "/api/v1/recurring-transactions";
	private static final LocalDate START = LocalDate.of(2027, 1, 15);
	private static final AccountSummaryResponse ACCOUNT = new AccountSummaryResponse(1L, "Bank",
			new CurrencyResponse("CRC", "Costa Rican colón", "₡"));
	private static final RecurringTransactionResponse RESPONSE = new RecurringTransactionResponse(3L, ACCOUNT, "Rent",
			TransactionType.OUTFLOW, new BigDecimal("500.0000"), null, RecurrenceFrequency.MONTHLY, START, null, START,
			true, 0);

	private RecurringTransactionService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(RecurringTransactionService.class);
		mockMvc = ControllerTestSupport.mockMvc(new RecurringTransactionController(service));
	}

	@Test
	void listDefaultsToAllSortedByNextDate() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("nextDate"));
		when(service.list(null, null, null, null, expected)).thenReturn(new PageImpl<>(List.of(RESPONSE), expected, 1));

		mockMvc.perform(get(PATH))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].amount").value("500.0000"))
				.andExpect(jsonPath("$.content[0].nextDate").value("2027-01-15"))
				.andExpect(jsonPath("$.content[0].endDate").value(nullValue()))
				.andExpect(jsonPath("$.page.totalElements").value(1));
	}

	@Test
	void listPassesFilters() throws Exception {
		PageRequest expected = PageRequest.of(0, 20, Sort.by("nextDate"));
		when(service.list(true, 1L, "rent", START, expected)).thenReturn(new PageImpl<>(List.of(), expected, 0));

		mockMvc.perform(get(PATH).param("active", "true").param("accountId", "1").param("description", "rent")
				.param("dueUntil", "2027-01-15"))
				.andExpect(status().isOk());

		verify(service).list(true, 1L, "rent", START, expected);
	}

	@Test
	void getUnknownReturns404() throws Exception {
		when(service.get(9L)).thenThrow(new ResourceNotFoundException("RecurringTransaction", 9L));

		mockMvc.perform(get(PATH + "/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("recurringTransaction.notFound"))
				.andExpect(jsonPath("$.args.id").value(9));
	}

	@Test
	void createReturns201() throws Exception {
		when(service.create(new RecurringTransactionCreateRequest(1L, "Rent", TransactionType.OUTFLOW,
				new BigDecimal("500"), null, RecurrenceFrequency.MONTHLY, START, null))).thenReturn(RESPONSE);

		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"accountId": 1, "description": "Rent", "type": "OUTFLOW", "amount": "500",
						 "frequency": "MONTHLY", "startDate": "2027-01-15"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(3));
	}

	@Test
	void createWithInvalidBodyReturns400() throws Exception {
		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"description": " ", "amount": "0"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.accountId.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.description.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.type.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.amount.code").value("Positive"))
				.andExpect(jsonPath("$.errors.frequency.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.startDate.code").value("NotNull"));

		verifyNoInteractions(service);
	}

	@Test
	void updateAndChangeActiveReturnTheRule() throws Exception {
		when(service.update(3L, new RecurringTransactionUpdateRequest("Rent", TransactionType.OUTFLOW,
				new BigDecimal("500"), 5L, RecurrenceFrequency.MONTHLY, START, START, 0L))).thenReturn(RESPONSE);
		when(service.changeActive(3L, new RecurringTransactionActiveRequest(false, 0L))).thenReturn(RESPONSE);

		mockMvc.perform(put(PATH + "/3").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"description": "Rent", "type": "OUTFLOW", "amount": "500", "categoryId": 5,
						 "frequency": "MONTHLY", "startDate": "2027-01-15", "endDate": "2027-01-15", "version": 0}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(3));
		mockMvc.perform(patch(PATH + "/3/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"active": false, "version": 0}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(3));
	}

	@Test
	void saveNextReturns201WithTheTransaction() throws Exception {
		UUID key = UUID.randomUUID();
		TransactionResponse transaction = new TransactionResponse(8L, START, ACCOUNT, "Rent", TransactionType.OUTFLOW,
				new BigDecimal("510.0000"), BigDecimal.ONE, new BigDecimal("510.00"), null, TransactionStatus.PROJECTED,
				null, null, null, null, 0);
		when(service.saveNext(3L, key, new RecurringTransactionSaveRequest(new BigDecimal("510"), null, 0L)))
				.thenReturn(transaction);

		mockMvc.perform(post(PATH + "/3/transactions").header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"amount": "510", "version": 0}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(8))
				.andExpect(jsonPath("$.status").value("PROJECTED"));
	}

	@Test
	void saveNextWithoutKeyOrVersionReturns400() throws Exception {
		mockMvc.perform(post(PATH + "/3/transactions").contentType(MediaType.APPLICATION_JSON)
				.content("{\"version\": 0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(post(PATH + "/3/transactions").header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON).content("{\"exchangeRate\": \"0\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.exchangeRate.code").value("Positive"))
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));

		verifyNoInteractions(service);
	}

	@Test
	void skipReturnsTheRule() throws Exception {
		when(service.skip(3L, new RecurringTransactionSkipRequest(0L))).thenReturn(RESPONSE);

		mockMvc.perform(post(PATH + "/3/skip").contentType(MediaType.APPLICATION_JSON).content("{\"version\": 0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(3));
		mockMvc.perform(post(PATH + "/3/skip").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));
	}
}
