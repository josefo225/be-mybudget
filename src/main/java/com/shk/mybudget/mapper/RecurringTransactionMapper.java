package com.shk.mybudget.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.RecurringTransactionCreateRequest;
import com.shk.mybudget.dto.request.RecurringTransactionUpdateRequest;
import com.shk.mybudget.dto.response.RecurringTransactionResponse;
import com.shk.mybudget.entity.RecurringTransaction;

@Mapper(uses = CurrencyMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface RecurringTransactionMapper {

	/** The service gives the amount (rounded or exact) and the next date ({@code null} = finished). */
	@Mapping(target = "amount", source = "amount")
	@Mapping(target = "nextDate", source = "nextDate")
	RecurringTransactionResponse toResponse(RecurringTransaction rule, BigDecimal amount, LocalDate nextDate);

	/** Relations, the next date and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "account", ignore = true)
	@Mapping(target = "category", ignore = true)
	@Mapping(target = "nextDate", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	RecurringTransaction toEntity(RecurringTransactionCreateRequest request);

	/** The request's version is only checked by the service, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "account", ignore = true)
	@Mapping(target = "category", ignore = true)
	@Mapping(target = "nextDate", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(RecurringTransactionUpdateRequest request, @MappingTarget RecurringTransaction rule);
}
