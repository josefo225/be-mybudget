package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of {@code POST /api/v1/accounts/{accountId}/imports}.
 *
 * @param exchangeRate to the user's base currency, for the new transactions without their own;
 *                     only needed when the account has another currency
 * @param rows         the preview's rows to save; the ones left out are not imported
 */
public record ImportRequest(
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
		@NotEmpty List<@NotNull @Valid ImportRowRequest> rows) {
}
