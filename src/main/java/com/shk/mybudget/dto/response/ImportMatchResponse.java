package com.shk.mybudget.dto.response;

import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionStatus;

/**
 * An existing transaction that can be a row of the file. It has the row's type and amount.
 *
 * @param transferTransactionId not {@code null} when it is one side of a transfer
 */
public record ImportMatchResponse(
		Long id,
		LocalDate date,
		String description,
		CategorySummaryResponse category,
		TransactionStatus status,
		Long transferTransactionId) {
}
