package com.shk.mybudget.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.request.TransferCreateRequest;
import com.shk.mybudget.dto.request.TransferUpdateRequest;
import com.shk.mybudget.dto.response.TransferResponse;
import com.shk.mybudget.service.TransferService;

import jakarta.validation.Valid;

/**
 * Transfers between the user's accounts. {@code id} is the id of either of its two transactions.
 * There is no list: {@code GET /transactions} shows both transactions.
 */
@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

	private final TransferService transferService;

	public TransferController(TransferService transferService) {
		this.transferService = transferService;
	}

	@GetMapping("/{id}")
	TransferResponse get(@PathVariable Long id) {
		return transferService.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TransferResponse create(@RequestHeader("Idempotency-Key") UUID idempotencyKey,
			@Valid @RequestBody TransferCreateRequest request) {
		return transferService.create(idempotencyKey, request);
	}

	@PutMapping("/{id}")
	TransferResponse update(@PathVariable Long id, @Valid @RequestBody TransferUpdateRequest request) {
		return transferService.update(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable Long id) {
		transferService.delete(id);
	}
}
