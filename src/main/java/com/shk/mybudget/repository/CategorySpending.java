package com.shk.mybudget.repository;

import java.math.BigDecimal;

/**
 * Result row of {@link BudgetRepository#findSpending}.
 */
public interface CategorySpending {

	Long getCategoryId();

	BigDecimal getSpent();
}
