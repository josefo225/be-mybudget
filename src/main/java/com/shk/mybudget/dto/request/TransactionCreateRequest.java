package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/transactions}.
 *
 * @param accountId       fixed after creation
 * @param amount          always positive, in the account's currency
 * @param exchangeRate    to the user's base currency; required when the account has another
 *                        currency, otherwise ignored (it is 1)
 * @param categoryId      optional
 * @param bankDate        optional, like the other bank fields: what the bank statement shows
 * @param bankReference   blank is stored as {@code null}
 * @param bankDescription blank is stored as {@code null}
 */
public record TransactionCreateRequest(
		@NotNull Long accountId,
		@NotNull LocalDate date,
		@NotBlank @Size(max = 255) String description,
		@NotNull TransactionType type,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
		Long categoryId,
		@NotNull TransactionStatus status,
		LocalDate bankDate,
		@Size(max = 120) String bankReference,
		@Size(max = 255) String bankDescription) {

	public TransactionCreateRequest {
		bankReference = bankReference == null || bankReference.isBlank() ? null : bankReference;
		bankDescription = bankDescription == null || bankDescription.isBlank() ? null : bankDescription;
	}
}
