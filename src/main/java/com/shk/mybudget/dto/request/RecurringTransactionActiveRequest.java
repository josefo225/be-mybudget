package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /api/v1/recurring-transactions/{id}/active}: closes ({@code false}) or
 * reopens ({@code true}) a rule.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record RecurringTransactionActiveRequest(
		@NotNull Boolean active,
		@NotNull Long version) {
}
