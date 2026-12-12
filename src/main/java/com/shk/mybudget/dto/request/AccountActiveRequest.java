package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /api/v1/accounts/{id}/active}: closes ({@code false}) or reopens
 * ({@code true}) an account.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record AccountActiveRequest(
		@NotNull Boolean active,
		@NotNull Long version) {
}
