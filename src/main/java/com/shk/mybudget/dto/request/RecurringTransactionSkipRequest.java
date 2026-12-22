package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/recurring-transactions/{id}/skip}: moves the rule to its following
 * date without creating a transaction.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record RecurringTransactionSkipRequest(@NotNull Long version) {
}
