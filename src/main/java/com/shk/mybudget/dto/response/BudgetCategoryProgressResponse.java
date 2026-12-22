package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/**
 * A category in a {@link BudgetProgressResponse}, with everything under it.
 *
 * @param spent     outflows - inflows; negative when more came in than went out
 * @param remaining {@code planned - spent}; negative when over budget
 */
public record BudgetCategoryProgressResponse(
		CategorySummaryResponse category,
		BigDecimal planned,
		BigDecimal spent,
		BigDecimal remaining,
		BudgetStatus status) {
}
