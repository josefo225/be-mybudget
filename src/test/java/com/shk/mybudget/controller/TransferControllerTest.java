package com.shk.mybudget.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.TransferCreateRequest;
import com.shk.mybudget.dto.request.TransferUpdateRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.dto.response.TransferResponse;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.TransferService;

class TransferControllerTest {

	private static final String PATH = "/api/v1/transfers";
	private static final UUID KEY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);
	private static final String BODY = """
			{"fromAccountId":1,"toAccountId":2,"date":"2026-12-20","description":"Savings","fromAmount":"100",
			 "toAmount":"51230","rate":"512.3","status":"PENDING"}""";
	private static final TransferResponse RESPONSE = new TransferResponse(
			side(10L, TransactionType.OUTFLOW, "100.0000", 11L), side(11L, TransactionType.INFLOW, "51230.0000", 10L),
			new BigDecimal("512.300000"));

	private TransferService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(TransferService.class);
		mockMvc = ControllerTestSupport.mockMvc(new TransferController(service));
	}

	@Test
	void getReturnsBothSidesAndTheRate() throws Exception {
		when(service.get(10L)).thenReturn(RESPONSE);

		mockMvc.perform(get(PATH + "/10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.from.id").value(10))
				.andExpect(jsonPath("$.from.amount").value("100.0000"))
				.andExpect(jsonPath("$.from.transferTransactionId").value(11))
				.andExpect(jsonPath("$.to.id").value(11))
				.andExpect(jsonPath("$.to.type").value("INFLOW"))
				.andExpect(jsonPath("$.rate").value("512.300000"));
	}

	@Test
	void getUnknownReturns404() throws Exception {
		when(service.get(9L)).thenThrow(new ResourceNotFoundException("Transfer", 9L));

		mockMvc.perform(get(PATH + "/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("transfer.notFound"));
	}

	@Test
	void createReturns201() throws Exception {
		when(service.create(KEY, new TransferCreateRequest(1L, 2L, DATE, "Savings", new BigDecimal("100"),
				new BigDecimal("51230"), new BigDecimal("512.3"), TransactionStatus.PENDING)))
				.thenReturn(RESPONSE);

		mockMvc.perform(post(PATH).header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.to.amount").value("51230.0000"));
	}

	@Test
	void createWithoutAnIdempotencyKeyReturns400() throws Exception {
		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	@Test
	void createWithAnEmptyBodyListsTheRequiredFields() throws Exception {
		mockMvc.perform(post(PATH).header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(7))
				.andExpect(jsonPath("$.errors.rate").doesNotExist());
	}

	@Test
	void updateNeedsDateDescriptionBothAmountsAndVersions() throws Exception {
		when(service.update(10L, new TransferUpdateRequest(DATE, "Savings", new BigDecimal("100"),
				new BigDecimal("51230"), null, 0L, 1L))).thenReturn(RESPONSE);

		mockMvc.perform(put(PATH + "/10").contentType(MediaType.APPLICATION_JSON)
				.content("{\"date\":\"" + DATE + "\",\"description\":\"Savings\",\"fromAmount\":\"100\","
						+ "\"toAmount\":\"51230\",\"fromVersion\":0,\"toVersion\":1}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.from.id").value(10));
		mockMvc.perform(put(PATH + "/10").contentType(MediaType.APPLICATION_JSON)
				.content("{\"description\":\" \",\"fromAmount\":\"-1\",\"fromVersion\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.date.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.description.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.fromAmount.code").value("Positive"))
				.andExpect(jsonPath("$.errors.toAmount.code").value("NotNull"))
				.andExpect(jsonPath("$.errors.toVersion.code").value("NotNull"));
	}

	@Test
	void deleteReturns204() throws Exception {
		mockMvc.perform(delete(PATH + "/10")).andExpect(status().isNoContent());

		verify(service).delete(10L);
	}

	private static TransactionResponse side(Long id, TransactionType type, String amount, Long otherId) {
		return new TransactionResponse(id, DATE, null, "Savings", type, new BigDecimal(amount), BigDecimal.ONE,
				BigDecimal.ONE, null, TransactionStatus.PENDING, null, null, null, otherId, 0);
	}
}
