package com.shk.mybudget.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/configuration}: sets a setting once, e.g.
 * {@code {"name": "baseCurrency", "value": "USD"}}.
 *
 * @param name  a known setting name (see {@code ConfigurationService})
 * @param value the setting's value as text; checked per setting
 */
public record ConfigurationCreateRequest(
		@NotBlank @Size(max = 100) String name,
		@NotBlank @Size(max = 500) String value) {
}
