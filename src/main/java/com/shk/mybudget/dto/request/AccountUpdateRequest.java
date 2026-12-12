package com.shk.mybudget.dto.request;

import com.shk.mybudget.entity.AccountType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/accounts/{id}}. The currency can't change.
 *
 * @param bank    optional; blank is stored as {@code null}
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record AccountUpdateRequest(
		@NotBlank @Size(max = 120) String name,
		@NotNull AccountType accountType,
		@Size(max = 120) String bank,
		@NotNull Long version) {

	public AccountUpdateRequest {
		bank = bank == null || bank.isBlank() ? null : bank;
	}
}
