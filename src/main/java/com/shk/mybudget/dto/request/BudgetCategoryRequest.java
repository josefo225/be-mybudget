package com.shk.mybudget.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * A category of a budget, inside {@link BudgetCreateRequest} and {@link BudgetUpdateRequest}.
 *
 * @param amount the planned amount, in the user's base currency
 */
public record BudgetCategoryRequest(
		@NotNull Long categoryId,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount) {
}
