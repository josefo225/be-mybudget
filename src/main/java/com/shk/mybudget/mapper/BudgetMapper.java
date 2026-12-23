package com.shk.mybudget.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.BudgetCreateRequest;
import com.shk.mybudget.dto.request.BudgetUpdateRequest;
import com.shk.mybudget.dto.response.BudgetBalanceResponse;
import com.shk.mybudget.dto.response.BudgetCategoryProgressResponse;
import com.shk.mybudget.dto.response.BudgetCategoryResponse;
import com.shk.mybudget.dto.response.BudgetProgressResponse;
import com.shk.mybudget.dto.response.BudgetResponse;
import com.shk.mybudget.dto.response.BudgetStatus;
import com.shk.mybudget.dto.response.BudgetTotalResponse;
import com.shk.mybudget.entity.Budget;
import com.shk.mybudget.entity.BudgetCategory;

/** The service gives the numbers (rounded or exact) and the categories already mapped and sorted. */
@Mapper(uses = CurrencyMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface BudgetMapper {

	@Mapping(target = "categories", source = "categories")
	BudgetResponse toResponse(Budget budget, BigDecimal totalInflow, BigDecimal totalOutflow, BigDecimal balance,
			List<BudgetCategoryResponse> categories);

	@Mapping(target = "amount", source = "amount")
	@Mapping(target = "exchangeRate", source = "exchangeRate")
	BudgetCategoryResponse toCategoryResponse(BudgetCategory budgetCategory, String fullName, BigDecimal amount,
			BigDecimal exchangeRate, BigDecimal baseAmount);

	@Mapping(target = "inflow", source = "inflow")
	@Mapping(target = "outflow", source = "outflow")
	@Mapping(target = "balance", source = "balance")
	@Mapping(target = "categories", source = "categories")
	BudgetProgressResponse toProgress(Budget budget, LocalDate startDate, LocalDate endDate,
			BudgetTotalResponse inflow, BudgetTotalResponse outflow, BudgetBalanceResponse balance,
			List<BudgetCategoryProgressResponse> categories);

	@Mapping(target = "amount", source = "amount")
	BudgetCategoryProgressResponse toCategoryProgress(BudgetCategory budgetCategory, String fullName,
			BigDecimal amount, BigDecimal planned, BigDecimal actual, BigDecimal remaining, BudgetStatus status);

	/** User, categories and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "categories", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	Budget toEntity(BudgetCreateRequest request);

	/** The categories are set by the service; the request's version is only checked, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "categories", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(BudgetUpdateRequest request, @MappingTarget Budget budget);
}
