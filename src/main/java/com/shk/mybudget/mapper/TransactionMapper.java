package com.shk.mybudget.mapper;

import java.math.BigDecimal;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Transaction;

@Mapper(uses = CurrencyMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface TransactionMapper {

	/** The service gives the numbers, rounded or exact. */
	@Mapping(target = "amount", source = "amount")
	@Mapping(target = "exchangeRate", source = "exchangeRate")
	@Mapping(target = "baseAmount", source = "baseAmount")
	TransactionResponse toResponse(Transaction transaction, BigDecimal amount, BigDecimal exchangeRate,
			BigDecimal baseAmount);

	/** Relations, exchange rate, idempotency key and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "account", ignore = true)
	@Mapping(target = "category", ignore = true)
	@Mapping(target = "exchangeRate", ignore = true)
	@Mapping(target = "idempotencyKey", ignore = true)
	@Mapping(target = "transferTransactionId", ignore = true)
	@Mapping(target = "version", ignore = true)
	Transaction toEntity(TransactionCreateRequest request);

	/** The request's version is only checked by the service, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "account", ignore = true)
	@Mapping(target = "category", ignore = true)
	@Mapping(target = "exchangeRate", ignore = true)
	@Mapping(target = "status", ignore = true)
	@Mapping(target = "idempotencyKey", ignore = true)
	@Mapping(target = "transferTransactionId", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(TransactionUpdateRequest request, @MappingTarget Transaction transaction);
}
