package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.TransactionType;

/**
 * The planned amount of a category in a {@link BudgetResponse}.
 *
 * @param amount       in {@code currency}
 * @param exchangeRate to the user's base currency
 * @param baseAmount   {@code amount * exchangeRate}, in the user's base currency
 */
public record BudgetCategoryResponse(
		CategorySummaryResponse category,
		TransactionType type,
		CurrencyResponse currency,
		BigDecimal amount,
		BigDecimal exchangeRate,
		BigDecimal baseAmount) {
}
