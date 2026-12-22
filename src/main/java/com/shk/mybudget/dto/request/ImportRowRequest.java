package com.shk.mybudget.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * A row of the preview the user confirmed, inside {@link ImportRequest}.
 *
 * @param description     of the new transaction; not used when {@code transactionId} is given
 * @param exchangeRate    only for this row; {@code null} = the request's
 * @param categoryId      of the new transaction; not used when {@code transactionId} is given
 * @param bankReference   blank is stored as {@code null}
 * @param bankDescription as in the preview: it tells the bank's movements apart
 * @param transactionId   the existing transaction this movement is; {@code null} = create one
 */
public record ImportRowRequest(
		@NotNull LocalDate date,
		@NotBlank @Size(max = 255) String description,
		@NotNull TransactionType type,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
		Long categoryId,
		@Size(max = 120) String bankReference,
		@NotBlank @Size(max = 255) String bankDescription,
		Long transactionId) {

	public ImportRowRequest {
		bankReference = bankReference == null || bankReference.isBlank() ? null : bankReference;
	}
}
