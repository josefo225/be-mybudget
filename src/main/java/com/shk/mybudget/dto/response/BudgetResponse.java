package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

/**
 * A budget with its planned amounts, in the user's base currency.
 *
 * @param total      sum of the planned amounts
 * @param categories sorted by name
 */
public record BudgetResponse(
		Long id,
		String name,
		BudgetPeriod period,
		boolean active,
		long version,
		BigDecimal total,
		List<BudgetCategoryResponse> categories) {
}
