package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.AccountType;

/**
 * An account with its balance (inflows - outflows, in the account's currency).
 */
public record AccountResponse(
		Long id,
		String name,
		CurrencyResponse currency,
		AccountType accountType,
		String bank,
		boolean active,
		long version,
		BigDecimal balance) {
}
