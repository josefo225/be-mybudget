package com.shk.mybudget.mapper;

import java.math.BigDecimal;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.GroupedAccountResponse;
import com.shk.mybudget.entity.Account;

@Mapper(uses = CurrencyMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface AccountMapper {

	AccountResponse toResponse(Account account, BigDecimal balance);

	GroupedAccountResponse toGroupedResponse(Account account, BigDecimal balance, BigDecimal baseBalance);

	/** User, currency and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "currency", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	Account toEntity(AccountCreateRequest request);

	/** The request's version is only checked by the service, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "currency", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(AccountUpdateRequest request, @MappingTarget Account account);
}
