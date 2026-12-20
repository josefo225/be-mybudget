package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionStatus;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/transfers}.
 *
 * @param fromAmount money out, in the source account's currency
 * @param toAmount   money in, in the destination account's currency; the same as
 *                   {@code fromAmount} when both have the same currency
 * @param rate       optional, {@code toAmount / fromAmount}: only checked against the amounts,
 *                   never stored (more decimals than a stored rate, so big amounts can match)
 * @param baseRate   from the source currency to the user's base currency; required when neither
 *                   account is in the base currency, otherwise ignored
 * @param status     of both transactions; not {@code INITIAL}
 */
public record TransferCreateRequest(
		@NotNull Long fromAccountId,
		@NotNull Long toAccountId,
		@NotNull LocalDate date,
		@NotBlank @Size(max = 255) String description,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal fromAmount,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal toAmount,
		@Positive @Digits(integer = 13, fraction = 12) BigDecimal rate,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal baseRate,
		@NotNull TransactionStatus status) {
}
