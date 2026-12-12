package com.shk.mybudget.dto.response;

/**
 * A single category.
 *
 * @param parentId {@code null} for a root category
 */
public record CategoryResponse(
		Long id,
		String name,
		String description,
		Long parentId,
		boolean active,
		long version) {
}
