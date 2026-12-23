package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.response.CategoryExpensesResponse;
import com.shk.mybudget.dto.response.ExpensesByCategoryResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.CurrencyMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.CategorySpending;
import com.shk.mybudget.repository.TransactionRepository;

/** Reports on the current user's transactions. */
@Service
@Transactional(readOnly = true)
public class ReportService {

	private static final Comparator<Category> BY_NAME = Comparator
			.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER)
			.thenComparing(Category::getId);

	private final TransactionRepository transactionRepository;
	private final AccountRepository accountRepository;
	private final CategoryRepository categoryRepository;
	private final CurrencyMapper currencyMapper;
	private final ConfigurationService configurationService;
	private final CurrentUser currentUser;

	public ReportService(TransactionRepository transactionRepository, AccountRepository accountRepository,
			CategoryRepository categoryRepository, CurrencyMapper currencyMapper,
			ConfigurationService configurationService, CurrentUser currentUser) {
		this.transactionRepository = transactionRepository;
		this.accountRepository = accountRepository;
		this.categoryRepository = categoryRepository;
		this.currencyMapper = currencyMapper;
		this.configurationService = configurationService;
		this.currentUser = currentUser;
	}

	/**
	 * What was spent in each category, at every level of the tree, between two dates (both
	 * included). A category's amount includes its descendants; those without expenses are left out.
	 *
	 * @param accountId        optional: only this account, in its own currency; {@code null} = all
	 *                         the accounts, in the base currency
	 * @param includeProjected {@code true} = also the planned ({@code PROJECTED}) transactions
	 * @param includeInactive  {@code true} = also the closed accounts; an account asked for by its id
	 *                         always counts
	 */
	public ExpensesByCategoryResponse expensesByCategory(LocalDate dateFrom, LocalDate dateTo, Long accountId,
			boolean includeProjected, boolean includeInactive) {
		Currency currency = currency(accountId);
		Map<Long, Category> categories = categoryRepository.findByUserId(currentUser.id()).stream()
				.collect(Collectors.toMap(Category::getId, Function.identity()));
		Map<Long, BigDecimal> spentByCategory = new HashMap<>();
		BigDecimal uncategorized = null;
		BigDecimal total = BigDecimal.ZERO;
		for (CategorySpending row : transactionRepository.findExpenses(currentUser.id(), accountId, dateFrom, dateTo,
				includeProjected, includeInactive)) {
			total = total.add(row.getSpent());
			if (row.getCategoryId() == null) {
				uncategorized = row.getSpent();
				continue;
			}
			// Also added to every ancestor.
			for (Long id = row.getCategoryId(); id != null; id = parentId(categories.get(id))) {
				spentByCategory.merge(id, row.getSpent(), BigDecimal::add);
			}
		}
		Decimals decimals = configurationService.decimals();
		List<Category> withExpenses = categories.values().stream()
				.filter(category -> spentByCategory.containsKey(category.getId()))
				.sorted(BY_NAME)
				.toList();
		return new ExpensesByCategoryResponse(dateFrom, dateTo, currencyMapper.toResponse(currency),
				decimals.roundAmount(total), uncategorized == null ? null : decimals.roundAmount(uncategorized),
				children(null, withExpenses, spentByCategory, decimals));
	}

	private Currency currency(Long accountId) {
		if (accountId == null) {
			return configurationService.baseCurrency();
		}
		return accountRepository.findByIdAndUserId(accountId, currentUser.id())
				.map(Account::getCurrency)
				.orElseThrow(() -> new ResourceNotFoundException("Account", accountId));
	}

	/** The categories directly under {@code parentId} ({@code null} = the roots), with their branches. */
	private static List<CategoryExpensesResponse> children(Long parentId, List<Category> categories,
			Map<Long, BigDecimal> spentByCategory, Decimals decimals) {
		return categories.stream()
				.filter(category -> Objects.equals(parentId(category), parentId))
				.map(category -> new CategoryExpensesResponse(category.getId(), category.getName(),
						category.isActive(), decimals.roundAmount(spentByCategory.get(category.getId())),
						children(category.getId(), categories, spentByCategory, decimals)))
				.toList();
	}

	private static Long parentId(Category category) {
		return category.getParent() == null ? null : category.getParent().getId();
	}
}
