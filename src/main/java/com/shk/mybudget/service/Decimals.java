package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How many decimals the responses show (the user's settings). Only for display: never round a
 * value that is stored or still used in a calculation.
 *
 * @param amount decimals of amounts and balances
 * @param rate   decimals of exchange rates
 */
public record Decimals(int amount, int rate) {

	/** Scale of the amount columns, NUMERIC(19,4). */
	static final int MAX_AMOUNT = 4;
	/** Scale of the exchange rate columns, NUMERIC(19,6). */
	static final int MAX_RATE = 6;

	BigDecimal roundAmount(BigDecimal value) {
		return value.setScale(amount, RoundingMode.HALF_UP);
	}

	BigDecimal roundRate(BigDecimal value) {
		return value.setScale(rate, RoundingMode.HALF_UP);
	}
}
