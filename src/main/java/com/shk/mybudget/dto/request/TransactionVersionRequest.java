package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * One transaction of a {@link TransactionsStatusRequest}.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record TransactionVersionRequest(
		@NotNull Long id,
		@NotNull Long version) {
}
