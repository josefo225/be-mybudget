package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

/**
 * A budget with its planned amounts. The totals are in the user's base currency.
 *
 * @param totalInflow  sum of the planned amounts to receive
 * @param totalOutflow sum of the planned amounts to spend
 * @param balance      {@code totalInflow - totalOutflow}
 * @param categories   sorted by name
 */
public record BudgetResponse(
		Long id,
		String name,
		BudgetPeriod period,
		boolean active,
		long version,
		BigDecimal totalInflow,
		BigDecimal totalOutflow,
		BigDecimal balance,
		List<BudgetCategoryResponse> categories) {
}
