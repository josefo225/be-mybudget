package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/**
 * The total of a budget's categories of one type, in a {@link BudgetProgressResponse}.
 *
 * @param actual    what was spent or received
 * @param remaining {@code planned - actual}; negative when over the plan
 */
public record BudgetTotalResponse(
		BigDecimal planned,
		BigDecimal actual,
		BigDecimal remaining,
		BudgetStatus status) {
}
