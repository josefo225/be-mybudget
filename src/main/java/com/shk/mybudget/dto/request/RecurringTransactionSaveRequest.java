package com.shk.mybudget.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of {@code POST /api/v1/recurring-transactions/{id}/transactions}: saves the rule's next
 * transaction.
 *
 * @param amount       only for this transaction; {@code null} = the rule's amount
 * @param exchangeRate to the user's base currency; required when the account has another
 *                     currency, otherwise ignored (it is 1)
 * @param version      the rule's version the client loaded; a different one means a conflict (409)
 */
public record RecurringTransactionSaveRequest(
		@Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
		@NotNull Long version) {
}
