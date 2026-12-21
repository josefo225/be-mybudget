package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * A group of accounts for the home page: by bank or by currency.
 *
 * @param bank                when grouped by bank; {@code null} for the accounts without a
 *                            bank (the UI shows "No bank"), and always when grouped by currency
 * @param currency            when grouped by currency, otherwise {@code null}
 * @param total               the plain sum of the balances, only when grouped by currency
 * @param baseTotal           the sum of the accounts' base balances that could be converted;
 *                            {@code null} when none could
 * @param baseTotalIncomplete true when an account's currency has no rate yet, so
 *                            {@code baseTotal} leaves it out
 * @param rates               the rates used, one per currency other than the base currency
 */
public record AccountGroupResponse(
		String bank,
		CurrencyResponse currency,
		BigDecimal total,
		BigDecimal baseTotal,
		boolean baseTotalIncomplete,
		List<CurrencyRateResponse> rates,
		List<GroupedAccountResponse> accounts) {
}
