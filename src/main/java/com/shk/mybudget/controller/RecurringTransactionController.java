package com.shk.mybudget.controller;

import java.time.LocalDate;
import java.util.UUID;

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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.request.RecurringTransactionActiveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionCreateRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSaveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSkipRequest;
import com.shk.mybudget.dto.request.RecurringTransactionUpdateRequest;
import com.shk.mybudget.dto.response.RecurringTransactionResponse;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.service.RecurringTransactionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/recurring-transactions")
public class RecurringTransactionController {

	private final RecurringTransactionService recurringTransactionService;

	public RecurringTransactionController(RecurringTransactionService recurringTransactionService) {
		this.recurringTransactionService = recurringTransactionService;
	}

	@GetMapping
	PagedModel<RecurringTransactionResponse> list(@RequestParam(required = false) Boolean active,
			@RequestParam(required = false) Long accountId, @RequestParam(required = false) String description,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueUntil,
			@SortDefault(sort = "nextDate") Pageable pageable) {
		return new PagedModel<>(recurringTransactionService.list(active, accountId, description, dueUntil, pageable));
	}

	@GetMapping("/{id}")
	RecurringTransactionResponse get(@PathVariable Long id) {
		return recurringTransactionService.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	RecurringTransactionResponse create(@Valid @RequestBody RecurringTransactionCreateRequest request) {
		return recurringTransactionService.create(request);
	}

	@PutMapping("/{id}")
	RecurringTransactionResponse update(@PathVariable Long id,
			@Valid @RequestBody RecurringTransactionUpdateRequest request) {
		return recurringTransactionService.update(id, request);
	}

	@PatchMapping("/{id}/active")
	RecurringTransactionResponse changeActive(@PathVariable Long id,
			@Valid @RequestBody RecurringTransactionActiveRequest request) {
		return recurringTransactionService.changeActive(id, request);
	}

	/** Creates the next transaction and moves the rule to its following date. */
	@PostMapping("/{id}/transactions")
	@ResponseStatus(HttpStatus.CREATED)
	TransactionResponse saveNext(@PathVariable Long id, @RequestHeader("Idempotency-Key") UUID idempotencyKey,
			@Valid @RequestBody RecurringTransactionSaveRequest request) {
		return recurringTransactionService.saveNext(id, idempotencyKey, request);
	}

	/** Moves the rule to its following date without creating a transaction. */
	@PostMapping("/{id}/skip")
	RecurringTransactionResponse skip(@PathVariable Long id,
			@Valid @RequestBody RecurringTransactionSkipRequest request) {
		return recurringTransactionService.skip(id, request);
	}
}
