package com.shk.mybudget.dto.response;

import java.util.List;

/**
 * A category in the tree returned by {@code GET /api/v1/categories}, with its children
 * (sorted by name, empty for a leaf).
 *
 * @param parentId {@code null} for a root category
 */
public record CategoryTreeResponse(
		Long id,
		String name,
		String description,
		Long parentId,
		boolean active,
		long version,
		List<CategoryTreeResponse> children) {
}
