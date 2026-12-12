package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /api/v1/categories/{id}/active}: closes ({@code false}, with all its
 * descendants) or reopens ({@code true}, only this category) a category.
 *
 * @param version the version the client loaded; a different one means a conflict (409)
 */
public record CategoryActiveRequest(
		@NotNull Boolean active,
		@NotNull Long version) {
}
