package com.shk.mybudget.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of {@code PUT /api/v1/transfers/{id}}: only the amounts change, always both. They follow
 * the same rules as in {@link TransferCreateRequest}.
 *
 * @param fromVersion the version of the source transaction the client loaded
 * @param toVersion   the version of the destination transaction; a different one in either
 *                    means a conflict (409)
 */
public record TransferUpdateRequest(
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal fromAmount,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal toAmount,
		@Positive @Digits(integer = 13, fraction = 12) BigDecimal rate,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal baseRate,
		@NotNull Long fromVersion,
		@NotNull Long toVersion) {
}
