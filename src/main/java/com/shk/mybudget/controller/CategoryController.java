package com.shk.mybudget.controller;

import java.util.List;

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

import com.shk.mybudget.dto.request.CategoryActiveRequest;
import com.shk.mybudget.dto.request.CategoryCreateRequest;
import com.shk.mybudget.dto.request.CategoryUpdateRequest;
import com.shk.mybudget.dto.response.CategoryResponse;
import com.shk.mybudget.dto.response.CategoryTreeResponse;
import com.shk.mybudget.service.CategoryService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

	private final CategoryService categoryService;

	public CategoryController(CategoryService categoryService) {
		this.categoryService = categoryService;
	}

	/** The whole tree, not paged: a user has few categories and the UI shows them as a tree. */
	@GetMapping
	List<CategoryTreeResponse> tree(@RequestParam(required = false) Boolean active,
			@RequestParam(required = false) String name) {
		return categoryService.tree(active, name);
	}

	@GetMapping("/{id}")
	CategoryResponse get(@PathVariable Long id) {
		return categoryService.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CategoryResponse create(@Valid @RequestBody CategoryCreateRequest request) {
		return categoryService.create(request);
	}

	@PutMapping("/{id}")
	CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CategoryUpdateRequest request) {
		return categoryService.update(id, request);
	}

	@PatchMapping("/{id}/active")
	CategoryResponse changeActive(@PathVariable Long id, @Valid @RequestBody CategoryActiveRequest request) {
		return categoryService.changeActive(id, request);
	}
}
