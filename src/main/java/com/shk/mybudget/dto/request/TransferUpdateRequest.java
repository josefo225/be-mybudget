package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/transfers/{id}}: the date, the description and both amounts,
 * changed on both sides. They follow the same rules as in {@link TransferCreateRequest}.
 *
 * @param fromVersion the version of the source transaction the client loaded
 * @param toVersion   the version of the destination transaction; a different one in either
 *                    means a conflict (409)
 */
public record TransferUpdateRequest(
		@NotNull LocalDate date,
		@NotBlank @Size(max = 255) String description,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal fromAmount,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal toAmount,
		@Positive @Digits(integer = 13, fraction = 12) BigDecimal rate,
		@NotNull Long fromVersion,
		@NotNull Long toVersion) {
}
