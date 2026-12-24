package com.shk.mybudget.dto.request;

import java.util.List;

import com.shk.mybudget.entity.TransactionStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /api/v1/transactions/status}.
 *
 * @param status       the new status of all of them
 * @param transactions without repeated ids; at most 100, the list's largest page
 */
public record TransactionsStatusRequest(
		@NotNull TransactionStatus status,
		@NotNull @Size(min = 1, max = 100) List<@NotNull @Valid TransactionVersionRequest> transactions) {
}
