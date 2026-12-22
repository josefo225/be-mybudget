package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.TransactionType;

/**
 * A rule to create transactions.
 *
 * @param category {@code null} when not categorized
 * @param endDate  {@code null} when it repeats until it is closed
 * @param nextDate date of the next transaction; {@code null} = finished (past its end date)
 */
public record RecurringTransactionResponse(
		Long id,
		AccountSummaryResponse account,
		String description,
		TransactionType type,
		BigDecimal amount,
		CategorySummaryResponse category,
		RecurrenceFrequency frequency,
		LocalDate startDate,
		LocalDate endDate,
		LocalDate nextDate,
		boolean active,
		long version) {
}
