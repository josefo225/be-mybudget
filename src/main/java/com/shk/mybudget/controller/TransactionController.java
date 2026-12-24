package com.shk.mybudget.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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

import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionStatusRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.request.TransactionsStatusRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.service.TransactionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

	private final TransactionService transactionService;

	public TransactionController(TransactionService transactionService) {
		this.transactionService = transactionService;
	}

	@GetMapping
	PagedModel<TransactionResponse> list(@RequestParam(required = false) Long accountId,
			@RequestParam(required = false) Long categoryId,
			@RequestParam(defaultValue = "false") boolean uncategorized,
			@RequestParam(defaultValue = "false") boolean includeInitial,
			@RequestParam(required = false) TransactionType type,
			@RequestParam(required = false) TransactionStatus status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
			@RequestParam(required = false) String description,
			@SortDefault(sort = "date", direction = Sort.Direction.DESC) Pageable pageable) {
		return new PagedModel<>(transactionService.list(accountId, categoryId, uncategorized, includeInitial, type,
				status, dateFrom, dateTo, description, pageable));
	}

	@GetMapping("/{id}")
	TransactionResponse get(@PathVariable Long id) {
		return transactionService.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TransactionResponse create(@RequestHeader("Idempotency-Key") UUID idempotencyKey,
			@Valid @RequestBody TransactionCreateRequest request) {
		return transactionService.create(idempotencyKey, request);
	}

	@PutMapping("/{id}")
	TransactionResponse update(@PathVariable Long id, @Valid @RequestBody TransactionUpdateRequest request) {
		return transactionService.update(id, request);
	}

	@PatchMapping("/{id}/status")
	TransactionResponse changeStatus(@PathVariable Long id, @Valid @RequestBody TransactionStatusRequest request) {
		return transactionService.changeStatus(id, request);
	}

	@PatchMapping("/status")
	List<TransactionResponse> changeStatuses(@Valid @RequestBody TransactionsStatusRequest request) {
		return transactionService.changeStatuses(request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable Long id) {
		transactionService.delete(id);
	}
}
