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
 * Body of {@code PUT /api/v1/transactions/{id}}. The account can't change, and the status has its
 * own endpoint. The fields follow the same rules as in {@link TransactionCreateRequest}.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record TransactionUpdateRequest(
		@NotNull LocalDate date,
		@NotBlank @Size(max = 255) String description,
		@NotNull TransactionType type,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
		Long categoryId,
		LocalDate bankDate,
		@Size(max = 120) String bankReference,
		@Size(max = 255) String bankDescription,
		@NotNull Long version) {

	public TransactionUpdateRequest {
		bankReference = bankReference == null || bankReference.isBlank() ? null : bankReference;
		bankDescription = bankDescription == null || bankDescription.isBlank() ? null : bankDescription;
	}
}
