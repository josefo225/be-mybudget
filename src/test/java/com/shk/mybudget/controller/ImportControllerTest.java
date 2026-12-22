package com.shk.mybudget.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.ImportFormat;
import com.shk.mybudget.dto.request.ImportRequest;
import com.shk.mybudget.dto.request.ImportRowRequest;
import com.shk.mybudget.dto.response.ImportPreviewResponse;
import com.shk.mybudget.dto.response.ImportResponse;
import com.shk.mybudget.dto.response.ImportRowResponse;
import com.shk.mybudget.dto.response.ImportRowStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.ImportService;

class ImportControllerTest {

	private static final String PATH = "/api/v1/accounts/1/imports";
	private static final byte[] CONTENT = { 1, 2, 3 };
	private static final MockMultipartFile FILE = new MockMultipartFile("file", "statement.xls", null, CONTENT);

	private ImportService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(ImportService.class);
		mockMvc = ControllerTestSupport.mockMvc(new ImportController(service));
	}

	@Test
	void previewReturnsTheRows() throws Exception {
		when(service.preview(1L, ImportFormat.BAC, CONTENT)).thenReturn(new ImportPreviewResponse(List.of(
				new ImportRowResponse(ImportRowStatus.MATCHED, LocalDate.of(2026, 12, 1), "SHOP",
						TransactionType.OUTFLOW, new BigDecimal("10.5000"), null, null, "REF", "SHOP", 7L, List.of()))));

		mockMvc.perform(multipart(PATH + "/preview").file(FILE).param("format", "BAC"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rows[0].status").value("MATCHED"))
				.andExpect(jsonPath("$.rows[0].amount").value("10.5000"))
				.andExpect(jsonPath("$.rows[0].transactionId").value(7));
	}

	@Test
	void previewWithoutFileOrFormatReturns400() throws Exception {
		mockMvc.perform(multipart(PATH + "/preview").param("format", "BAC"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));
		mockMvc.perform(multipart(PATH + "/preview").file(FILE).param("format", "PDF"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.invalid"));

		verifyNoInteractions(service);
	}

	@Test
	void previewOfUnknownAccountReturns404() throws Exception {
		when(service.preview(1L, ImportFormat.BAC, CONTENT)).thenThrow(new ResourceNotFoundException("Account", 1L));

		mockMvc.perform(multipart(PATH + "/preview").file(FILE).param("format", "BAC"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("account.notFound"));
	}

	@Test
	void createReturnsTheCounts() throws Exception {
		when(service.create(1L, new ImportRequest(new BigDecimal("510.25"), List.of(new ImportRowRequest(
				LocalDate.of(2026, 12, 1), "Lunch", TransactionType.OUTFLOW, new BigDecimal("10.5"), null, 5L, "REF",
				"SHOP", null))))).thenReturn(new ImportResponse(1, 0, 0));

		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"exchangeRate": "510.25", "rows": [{"date": "2026-12-01", "description": "Lunch",
						 "type": "OUTFLOW", "amount": "10.5", "categoryId": 5, "bankReference": "REF",
						 "bankDescription": "SHOP"}]}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.created").value(1))
				.andExpect(jsonPath("$.skipped").value(0));
	}

	@Test
	void createWithInvalidBodyReturns400() throws Exception {
		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"rows\": []}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.rows.code").value("NotEmpty"));
		mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"rows\": [{\"amount\": \"0\"}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['rows[0].amount'].code").value("Positive"))
				.andExpect(jsonPath("$.errors['rows[0].bankDescription'].code").value("NotBlank"));

		verifyNoInteractions(service);
	}
}
