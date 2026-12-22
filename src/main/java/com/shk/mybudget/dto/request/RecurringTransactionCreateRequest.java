package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.TransactionType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/recurring-transactions}.
 *
 * @param accountId  fixed after creation
 * @param amount     always positive, in the account's currency
 * @param categoryId optional
 * @param startDate  date of the first transaction; the others are counted from it
 * @param endDate    optional last date, included; none = it repeats until it is closed
 */
public record RecurringTransactionCreateRequest(
		@NotNull Long accountId,
		@NotBlank @Size(max = 255) String description,
		@NotNull TransactionType type,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		Long categoryId,
		@NotNull RecurrenceFrequency frequency,
		@NotNull LocalDate startDate,
		LocalDate endDate) {
}
