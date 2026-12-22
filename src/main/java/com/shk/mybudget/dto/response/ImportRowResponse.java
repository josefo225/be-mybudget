package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.shk.mybudget.entity.TransactionType;

/**
 * A row of the file, with what to do with it.
 *
 * @param exchangeRate  only when the file has it
 * @param category      only when the file has it
 * @param transactionId the suggested match; {@code null} when the row is not {@code MATCHED}
 * @param matches       every transaction it can be, the most likely first
 */
public record ImportRowResponse(
		ImportRowStatus status,
		LocalDate date,
		String description,
		TransactionType type,
		BigDecimal amount,
		BigDecimal exchangeRate,
		CategorySummaryResponse category,
		String bankReference,
		String bankDescription,
		Long transactionId,
		List<ImportMatchResponse> matches) {
}
