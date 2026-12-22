package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/** The planned amount of a category in a {@link BudgetResponse}. */
public record BudgetCategoryResponse(CategorySummaryResponse category, BigDecimal amount) {
}
