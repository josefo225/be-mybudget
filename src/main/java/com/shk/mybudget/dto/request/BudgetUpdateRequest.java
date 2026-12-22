package com.shk.mybudget.dto.request;

import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/budgets/{id}}.
 *
 * @param categories the whole new list: a stored category that is missing here is removed
 * @param version    the version the client loaded; a different one means a conflict (409)
 */
public record BudgetUpdateRequest(
		@NotBlank @Size(max = 120) String name,
		@NotNull BudgetPeriod period,
		@NotEmpty List<@NotNull @Valid BudgetCategoryRequest> categories,
		@NotNull Long version) {
}
