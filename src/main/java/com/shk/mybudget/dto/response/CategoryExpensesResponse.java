package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * What was spent in a category, its descendants included.
 *
 * @param spent    outflows - inflows; negative when the refunds are more than the expenses
 * @param children only those with expenses, sorted by name
 */
public record CategoryExpensesResponse(
		Long id,
		String name,
		boolean active,
		BigDecimal spent,
		List<CategoryExpensesResponse> children) {
}
