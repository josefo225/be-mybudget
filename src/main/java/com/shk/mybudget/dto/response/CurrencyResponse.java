package com.shk.mybudget.dto.response;

/**
 * A currency as the frontend shows it.
 *
 * @param code   ISO 4217 code, e.g. CRC
 * @param symbol display symbol, e.g. ₡
 */
public record CurrencyResponse(String code, String name, String symbol) {
}
