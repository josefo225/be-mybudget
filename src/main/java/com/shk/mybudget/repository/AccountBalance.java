package com.shk.mybudget.repository;

import java.math.BigDecimal;

/**
 * Result row of {@link AccountRepository#findBalances}.
 */
public interface AccountBalance {

	Long getAccountId();

	BigDecimal getBalance();
}
