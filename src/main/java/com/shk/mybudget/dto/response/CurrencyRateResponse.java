package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/**
 * A rate used to convert a currency to the user's base currency.
 *
 * @param rate the newest rate the user recorded for that currency
 */
public record CurrencyRateResponse(String currencyCode, BigDecimal rate) {
}
