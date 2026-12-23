package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.TransactionType;

/**
 * A category in a {@link BudgetProgressResponse}, with everything under it.
 *
 * @param actual    what was spent (outflows - inflows) or, for an {@code INFLOW}, received (inflows -
 *                  outflows); negative when more moved the other way
 * @param remaining {@code planned - actual}; negative when over the plan
 */
public record BudgetCategoryProgressResponse(
		CategorySummaryResponse category,
		TransactionType type,
		BigDecimal planned,
		BigDecimal actual,
		BigDecimal remaining,
		BudgetStatus status) {
}
