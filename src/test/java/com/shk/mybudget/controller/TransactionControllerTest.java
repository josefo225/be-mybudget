package com.shk.mybudget.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionStatusRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.request.TransactionVersionRequest;
import com.shk.mybudget.dto.request.TransactionsStatusRequest;
import com.shk.mybudget.dto.response.AccountSummaryResponse;
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.TransactionService;

class TransactionControllerTest {

	private static final String PATH = "/api/v1/transactions";
	private static final UUID KEY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);
	private static final String BODY = """
			{"accountId":1,"date":"2026-12-20","description":"Lunch","type":"OUTFLOW","amount":"10.5",
			 "exchangeRate":"0.00195","categoryId":5,"status":"PENDING"}""";
	private static final TransactionResponse RESPONSE = new TransactionResponse(7L, DATE,
			new AccountSummaryResponse(1L, "Wallet", new CurrencyResponse("CRC", "Costa Rican colón", "₡")), "Lunch",
			TransactionType.OUTFLOW, new BigDecimal("10.5000"), new BigDecimal("0.001950"), new BigDecimal("0.02"),
			new CategorySummaryResponse(5L, "Food"), TransactionStatus.PENDING, null, null, null, 8L, 0);

	private TransactionService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(TransactionService.class);
		mockMvc = ControllerTestSupport.mockMvc(new TransactionController(service));
	}

	@Test
	void listWithoutFiltersIsSortedByNewestDate() throws Exception {
		PageRequest page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "date"));
		when(service.list(null, null, false, false, null, null, null, null, null, page))
				.thenReturn(new PageImpl<>(List.of(RESPONSE), page, 1));

		mockMvc.perform(get(PATH))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(7))
				.andExpect(jsonPath("$.content[0].date").value("2026-12-20"))
				.andExpect(jsonPath("$.content[0].amount").value("10.5000"))
				.andExpect(jsonPath("$.content[0].exchangeRate").value("0.001950"))
				.andExpect(jsonPath("$.content[0].baseAmount").value("0.02"))
				.andExpect(jsonPath("$.content[0].account.currency.code").value("CRC"))
				.andExpect(jsonPath("$.content[0].category.name").value("Food"))
				.andExpect(jsonPath("$.content[0].transferTransactionId").value(8))
				.andExpect(jsonPath("$.page.totalElements").value(1));
	}

	@Test
	void listPassesEveryFilter() throws Exception {
		when(service.list(eq(1L), eq(5L), eq(true), eq(true), eq(TransactionType.OUTFLOW), eq(TransactionStatus.PENDING),
				eq(DATE), eq(DATE.plusDays(1)), eq("lun"), any())).thenReturn(new PageImpl<>(List.of(RESPONSE)));

		mockMvc.perform(get(PATH).param("accountId", "1").param("categoryId", "5")
				.param("uncategorized", "true").param("includeInitial", "true").param("type", "OUTFLOW")
				.param("status", "PENDING").param("dateFrom", "2026-12-20").param("dateTo", "2026-12-21")
				.param("description", "lun"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(7));
	}

	@Test
	void listWithAnInvalidFilterReturns400() throws Exception {
		mockMvc.perform(get(PATH).param("status", "NOPE")).andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH).param("dateFrom", "20/12/2026")).andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	@Test
	void getUnknownReturns404() throws Exception {
		when(service.get(9L)).thenThrow(new ResourceNotFoundException("Transaction", 9L));

		mockMvc.perform(get(PATH + "/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("transaction.notFound"));
	}

	@Test
	void createReturns201() throws Exception {
		when(service.create(KEY, new TransactionCreateRequest(1L, DATE, "Lunch", TransactionType.OUTFLOW,
				new BigDecimal("10.5"), new BigDecimal("0.00195"), 5L, TransactionStatus.PENDING, null, null, null)))
				.thenReturn(RESPONSE);

		mockMvc.perform(post(PATH).header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(7));
	}

	@Test
	void createWithoutAValidIdempotencyKeyReturns400() throws Exception {
		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(post(PATH).header("Idempotency-Key", "abc").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	@Test
	void createWithInvalidNumbersReturns400WithTheLimits() throws Exception {
		mockMvc.perform(post(PATH).header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
				.content(BODY.replace("10.5", "10.12345").replace("0.00195", "-1")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.amount.code").value("Digits"))
				.andExpect(jsonPath("$.errors.amount.args.fraction").value(4))
				.andExpect(jsonPath("$.errors.exchangeRate.code").value("Positive"));
		verifyNoInteractions(service);
	}

	@Test
	void createWithAnEmptyBodyListsTheRequiredFields() throws Exception {
		mockMvc.perform(post(PATH).header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.accountId.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.date.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.description.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.type.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.amount.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.status.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.exchangeRate").doesNotExist());
	}

	@Test
	void updateReturnsTheTransaction() throws Exception {
		when(service.update(7L, new TransactionUpdateRequest(DATE, "Lunch", TransactionType.OUTFLOW,
				new BigDecimal("10.5"), null, null, DATE, "REF", null, 2L))).thenReturn(RESPONSE);

		mockMvc.perform(put(PATH + "/7").contentType(MediaType.APPLICATION_JSON).content("""
				{"date":"2026-12-20","description":"Lunch","type":"OUTFLOW","amount":"10.5",
				 "bankDate":"2026-12-20","bankReference":"REF","bankDescription":" ","version":2}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(7));
	}

	@Test
	void changeStatusReturnsTheTransaction() throws Exception {
		when(service.changeStatus(7L, new TransactionStatusRequest(TransactionStatus.RECONCILED, 2L)))
				.thenReturn(RESPONSE);

		mockMvc.perform(patch(PATH + "/7/status").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"RECONCILED\",\"version\":2}"))
				.andExpect(status().isOk());
		mockMvc.perform(patch(PATH + "/7/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));
	}

	@Test
	void changeStatusesReturnsTheTransactions() throws Exception {
		when(service.changeStatuses(new TransactionsStatusRequest(TransactionStatus.RECONCILED,
				List.of(new TransactionVersionRequest(7L, 2L), new TransactionVersionRequest(8L, 0L)))))
				.thenReturn(List.of(RESPONSE));

		mockMvc.perform(patch(PATH + "/status").contentType(MediaType.APPLICATION_JSON).content("""
				{"status":"RECONCILED","transactions":[{"id":7,"version":2},{"id":8,"version":0}]}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(7))
				.andExpect(jsonPath("$[0].amount").value("10.5000"));
	}

	@Test
	void changeStatusesWithAnInvalidBodyReturns400() throws Exception {
		String tooMany = String.join(",", Collections.nCopies(101, "{\"id\":7,\"version\":2}"));

		mockMvc.perform(patch(PATH + "/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.status.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.transactions.code").value("NotNull"));
		for (String list : List.of("", tooMany)) {
			mockMvc.perform(patch(PATH + "/status").contentType(MediaType.APPLICATION_JSON)
					.content("{\"status\":\"PENDING\",\"transactions\":[" + list + "]}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("request.validation"))
					.andExpect(jsonPath("$.errors.transactions.code").value("Size"))
					.andExpect(jsonPath("$.errors.transactions.args.max").value(100));
		}
		mockMvc.perform(patch(PATH + "/status").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"PENDING\",\"transactions\":[{\"id\":7}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['transactions[0].version'].code").value("NotNull"));
		verifyNoInteractions(service);
	}

	@Test
	void changeStatusesConflictSaysWhichTransactionChanged() throws Exception {
		when(service.changeStatuses(any()))
				.thenThrow(new ObjectOptimisticLockingFailureException(Transaction.class, 7L));

		mockMvc.perform(patch(PATH + "/status").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"PENDING\",\"transactions\":[{\"id\":7,\"version\":2}]}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("conflict.version"))
				.andExpect(jsonPath("$.args.id").value(7));
	}

	@Test
	void deleteReturns204() throws Exception {
		mockMvc.perform(delete(PATH + "/7")).andExpect(status().isNoContent());

		verify(service).delete(7L);
	}
}
