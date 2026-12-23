package com.shk.mybudget.dto.request;

import java.math.BigDecimal;

import com.shk.mybudget.entity.TransactionType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * A category of a budget, inside {@link BudgetCreateRequest} and {@link BudgetUpdateRequest}.
 *
 * @param type         {@code INFLOW} = money to receive, {@code OUTFLOW} = money to spend
 * @param amount       the planned amount, in the currency of {@code currencyCode}
 * @param exchangeRate to the user's base currency; required for another currency, otherwise ignored
 *                     (it is 1)
 */
public record BudgetCategoryRequest(
		@NotNull Long categoryId,
		@NotNull TransactionType type,
		@NotBlank @Size(min = 3, max = 3) String currencyCode,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate) {
}
