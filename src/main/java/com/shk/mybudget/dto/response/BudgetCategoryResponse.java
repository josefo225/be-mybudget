package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.TransactionType;

/** The planned amount of a category in a {@link BudgetResponse}. */
public record BudgetCategoryResponse(CategorySummaryResponse category, TransactionType type, BigDecimal amount) {
}
