package com.shk.mybudget.dto.response;

import java.time.LocalDate;
import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

/**
 * A budget compared to what was received and spent in one period, in the user's base currency. The
 * totals are those of the budget's categories: other transactions are not included.
 *
 * @param endDate    last day of the period, included
 * @param inflow     total of the {@code INFLOW} categories; {@code null} if there are none
 * @param outflow    total of the {@code OUTFLOW} categories; {@code null} if there are none
 * @param categories sorted by name
 */
public record BudgetProgressResponse(
		Long id,
		String name,
		BudgetPeriod period,
		LocalDate startDate,
		LocalDate endDate,
		BudgetTotalResponse inflow,
		BudgetTotalResponse outflow,
		BudgetBalanceResponse balance,
		List<BudgetCategoryProgressResponse> categories) {
}
