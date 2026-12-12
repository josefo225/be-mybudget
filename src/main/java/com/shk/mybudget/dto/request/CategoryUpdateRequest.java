package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/categories/{id}}. Changing {@code parentId} moves the category
 * (with its descendants) in the tree.
 *
 * @param description optional; blank is stored as {@code null}
 * @param parentId    optional; {@code null} makes it a root category
 * @param version     the version the client loaded; a different one means a conflict (409)
 */
public record CategoryUpdateRequest(
		@NotBlank @Size(max = 120) String name,
		@Size(max = 255) String description,
		Long parentId,
		@NotNull Long version) {

	public CategoryUpdateRequest {
		description = description == null || description.isBlank() ? null : description;
	}
}
