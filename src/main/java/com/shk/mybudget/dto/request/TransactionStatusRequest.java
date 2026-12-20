package com.shk.mybudget.dto.request;

import com.shk.mybudget.entity.TransactionStatus;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /api/v1/transactions/{id}/status}.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record TransactionStatusRequest(
		@NotNull TransactionStatus status,
		@NotNull Long version) {
}
