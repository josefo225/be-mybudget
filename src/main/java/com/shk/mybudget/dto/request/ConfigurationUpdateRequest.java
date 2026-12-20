package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/configuration/{name}}.
 *
 * @param value       the setting's value as text; checked per setting
 * @param description optional; blank is stored as {@code null}
 * @param version     the version the client loaded; a different one means a conflict (409)
 */
public record ConfigurationUpdateRequest(
		@NotBlank @Size(max = 500) String value,
		@Size(max = 255) String description,
		@NotNull Long version) {

	public ConfigurationUpdateRequest {
		description = description == null || description.isBlank() ? null : description;
	}
}
