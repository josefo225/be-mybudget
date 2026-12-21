package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

import com.shk.mybudget.entity.AccountType;

/**
 * An account inside an {@link AccountGroupResponse}: the fields of {@link AccountResponse}
 * plus its balance in the base currency.
 *
 * @param balance     in the account's currency
 * @param baseBalance {@code balance} times the newest rate of its currency; {@code null} when
 *                    that currency has no rate yet
 */
public record GroupedAccountResponse(
		Long id,
		String name,
		CurrencyResponse currency,
		AccountType accountType,
		String bank,
		boolean active,
		long version,
		BigDecimal balance,
		BigDecimal baseBalance) {
}
