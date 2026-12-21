package com.shk.mybudget.repository;

import java.math.BigDecimal;

/**
 * Result row of {@link AccountRepository#findLatestRates}.
 */
public interface CurrencyRate {

	Long getCurrencyId();

	BigDecimal getRate();
}
