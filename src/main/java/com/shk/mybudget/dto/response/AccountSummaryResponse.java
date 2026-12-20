package com.shk.mybudget.dto.response;

/** An account inside another resource (e.g. a transaction), without its balance. */
public record AccountSummaryResponse(Long id, String name, CurrencyResponse currency) {
}
