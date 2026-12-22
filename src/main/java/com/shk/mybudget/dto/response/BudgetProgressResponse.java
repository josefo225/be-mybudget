package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

/**
 * A budget compared to what was spent in one period, in the user's base currency. The totals are
 * those of the budget's categories: other spending is not included.
 *
 * @param endDate    last day of the period, included
 * @param categories sorted by name
 */
public record BudgetProgressResponse(
		Long id,
		String name,
		BudgetPeriod period,
		LocalDate startDate,
		LocalDate endDate,
		BigDecimal planned,
		BigDecimal spent,
		BigDecimal remaining,
		BudgetStatus status,
		List<BudgetCategoryProgressResponse> categories) {
}
