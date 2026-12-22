package com.shk.mybudget.dto.request;

import java.util.List;

import com.shk.mybudget.entity.BudgetPeriod;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/budgets}.
 *
 * @param categories at least one, without repeats; none can be an ancestor of another
 */
public record BudgetCreateRequest(
		@NotBlank @Size(max = 120) String name,
		@NotNull BudgetPeriod period,
		@NotEmpty List<@NotNull @Valid BudgetCategoryRequest> categories) {
}
