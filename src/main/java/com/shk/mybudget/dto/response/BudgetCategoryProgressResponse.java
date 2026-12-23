package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.TransactionType;

/**
 * A category in a {@link BudgetProgressResponse}, with everything under it. Except {@code amount},
 * everything is in the user's base currency.
 *
 * @param fullName  the category's name after those of its ancestors: {@code Food > Restaurants}
 * @param amount    the planned amount in {@code currency}, as the user wrote it
 * @param planned   {@code amount} converted with the budget's exchange rate
 * @param actual    what was spent (outflows - inflows) or, for an {@code INFLOW}, received (inflows -
 *                  outflows); negative when more moved the other way
 * @param remaining {@code planned - actual}; negative when over the plan
 */
public record BudgetCategoryProgressResponse(
		CategorySummaryResponse category,
		String fullName,
		TransactionType type,
		CurrencyResponse currency,
		BigDecimal amount,
		BigDecimal planned,
		BigDecimal actual,
		BigDecimal remaining,
		BudgetStatus status) {
}
