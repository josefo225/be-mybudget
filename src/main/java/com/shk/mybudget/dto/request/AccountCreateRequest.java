package com.shk.mybudget.dto.request;

import com.shk.mybudget.entity.AccountType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/accounts}.
 *
 * @param currencyCode ISO 4217 code; fixed after creation
 * @param bank         optional (e.g. cash accounts have none); blank is stored as {@code null}
 */
public record AccountCreateRequest(
		@NotBlank @Size(max = 120) String name,
		@NotBlank @Size(min = 3, max = 3) String currencyCode,
		@NotNull AccountType accountType,
		@Size(max = 120) String bank) {

	public AccountCreateRequest {
		bank = bank == null || bank.isBlank() ? null : bank;
	}
}
