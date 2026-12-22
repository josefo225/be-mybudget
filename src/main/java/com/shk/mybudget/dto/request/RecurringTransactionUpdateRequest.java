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
 * Body of {@code PUT /api/v1/recurring-transactions/{id}}. The account can't change.
 *
 * @param startDate another one restarts the rule from that date
 * @param endDate   optional last date, included; {@code null} removes it
 * @param version   the version the client loaded; a different one means a conflict (409)
 */
public record RecurringTransactionUpdateRequest(
		@NotBlank @Size(max = 255) String description,
		@NotNull TransactionType type,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		Long categoryId,
		@NotNull RecurrenceFrequency frequency,
		@NotNull LocalDate startDate,
		LocalDate endDate,
		@NotNull Long version) {
}
