package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What was spent in each category between two dates, both included.
 *
 * @param currency      the account's currency, or the base currency for all accounts
 * @param total         every expense, those without a category included
 * @param uncategorized expenses without a category; {@code null} if there are none
 * @param categories    the root categories with expenses, sorted by name
 */
public record ExpensesByCategoryResponse(
		LocalDate dateFrom,
		LocalDate dateTo,
		CurrencyResponse currency,
		BigDecimal total,
		BigDecimal uncategorized,
		List<CategoryExpensesResponse> categories) {
}
