package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/** What is left in a {@link BudgetProgressResponse}: the inflow total - the outflow total. */
public record BudgetBalanceResponse(BigDecimal planned, BigDecimal actual) {
}
