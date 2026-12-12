package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/categories}.
 *
 * @param description optional; blank is stored as {@code null}
 * @param parentId    optional; {@code null} creates a root category
 */
public record CategoryCreateRequest(
		@NotBlank @Size(max = 120) String name,
		@Size(max = 255) String description,
		Long parentId) {

	public CategoryCreateRequest {
		description = description == null || description.isBlank() ? null : description;
	}
}
