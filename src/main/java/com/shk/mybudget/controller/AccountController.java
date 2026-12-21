package com.shk.mybudget.controller;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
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

import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountGroupBy;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountGroupResponse;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.service.AccountService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

	private final AccountService accountService;

	public AccountController(AccountService accountService) {
		this.accountService = accountService;
	}

	@GetMapping
	PagedModel<AccountResponse> list(@RequestParam(required = false) Boolean active,
			@RequestParam(required = false) String name,
			@RequestParam(defaultValue = "true") boolean includeProjected,
			@SortDefault(sort = "name") Pageable pageable) {
		return new PagedModel<>(accountService.list(active, name, includeProjected, pageable));
	}

	/** All the accounts in groups, for the home page. Not paged: a user's accounts are few. */
	@GetMapping("/groups")
	List<AccountGroupResponse> groups(@RequestParam AccountGroupBy by, @RequestParam(required = false) Boolean active,
			@RequestParam(defaultValue = "true") boolean includeProjected) {
		return accountService.groups(by, active, includeProjected);
	}

	@GetMapping("/{id}")
	AccountResponse get(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean includeProjected) {
		return accountService.get(id, includeProjected);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	AccountResponse create(@Valid @RequestBody AccountCreateRequest request) {
		return accountService.create(request);
	}

	@PutMapping("/{id}")
	AccountResponse update(@PathVariable Long id, @Valid @RequestBody AccountUpdateRequest request) {
		return accountService.update(id, request);
	}

	@PatchMapping("/{id}/active")
	AccountResponse changeActive(@PathVariable Long id, @Valid @RequestBody AccountActiveRequest request) {
		return accountService.changeActive(id, request);
	}
}
