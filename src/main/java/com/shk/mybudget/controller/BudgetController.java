package com.shk.mybudget.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.request.BudgetActiveRequest;
import com.shk.mybudget.dto.request.BudgetCreateRequest;
import com.shk.mybudget.dto.request.BudgetUpdateRequest;
import com.shk.mybudget.dto.response.BudgetProgressResponse;
import com.shk.mybudget.dto.response.BudgetResponse;
import com.shk.mybudget.service.BudgetService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/budgets")
public class BudgetController {

	private final BudgetService budgetService;

	public BudgetController(BudgetService budgetService) {
		this.budgetService = budgetService;
	}

	@GetMapping
	PagedModel<BudgetResponse> list(@RequestParam(required = false) Boolean active,
			@RequestParam(required = false) String name, @SortDefault(sort = "name") Pageable pageable) {
		return new PagedModel<>(budgetService.list(active, name, pageable));
	}

	@GetMapping("/{id}")
	BudgetResponse get(@PathVariable Long id) {
		return budgetService.get(id);
	}

	/** The budget compared to what was spent in the period that starts on {@code startDate}. */
	@GetMapping("/{id}/progress")
	BudgetProgressResponse progress(@PathVariable Long id,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
			@RequestParam(defaultValue = "false") boolean includeProjected) {
		return budgetService.progress(id, startDate, includeProjected);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	BudgetResponse create(@Valid @RequestBody BudgetCreateRequest request) {
		return budgetService.create(request);
	}

	@PutMapping("/{id}")
	BudgetResponse update(@PathVariable Long id, @Valid @RequestBody BudgetUpdateRequest request) {
		return budgetService.update(id, request);
	}

	@PatchMapping("/{id}/active")
	BudgetResponse changeActive(@PathVariable Long id, @Valid @RequestBody BudgetActiveRequest request) {
		return budgetService.changeActive(id, request);
	}
}
