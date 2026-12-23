package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.BudgetActiveRequest;
import com.shk.mybudget.dto.request.BudgetCategoryRequest;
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
import com.shk.mybudget.entity.BudgetPeriod;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.BudgetMapper;
import com.shk.mybudget.repository.BudgetRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.CategorySpending;
import com.shk.mybudget.repository.CurrencyRepository;

/**
 * The current user's budgets: money to receive ({@code INFLOW}) and to spend ({@code OUTFLOW}) in each
 * category. Each one is planned in its own currency, with an exchange rate the user writes; it is
 * compared and added in the user's base currency. Rules:
 * <ul>
 * <li>names are unique, closed budgets included;</li>
 * <li>a budgeted category covers all its descendants, so a budget can't have a category together
 * with one of its ancestors;</li>
 * <li>a category added to a budget must be open; it stays (and counts) if it is closed later.</li>
 * </ul>
 * Moving a category can still leave it under another one of the same budget. That is allowed: its
 * spending counts once, in the nearest budgeted category, and the budget's next update must fix it.
 */
@Service
@Transactional(readOnly = true)
public class BudgetService {

	private static final Logger log = LoggerFactory.getLogger(BudgetService.class);

	/** Alphabetical, with accents where people expect them ({@code Á} with the {@code A}). */
	private static final Collator NAME_ORDER = Collator.getInstance(Locale.ROOT);

	private final BudgetRepository budgetRepository;
	private final CategoryRepository categoryRepository;
	private final CurrencyRepository currencyRepository;
	private final BudgetMapper budgetMapper;
	private final ConfigurationService configurationService;
	private final CurrentUser currentUser;

	public BudgetService(BudgetRepository budgetRepository, CategoryRepository categoryRepository,
			CurrencyRepository currencyRepository, BudgetMapper budgetMapper,
			ConfigurationService configurationService, CurrentUser currentUser) {
		this.budgetRepository = budgetRepository;
		this.categoryRepository = categoryRepository;
		this.currencyRepository = currencyRepository;
		this.budgetMapper = budgetMapper;
		this.configurationService = configurationService;
		this.currentUser = currentUser;
	}

	/**
	 * @param active optional filter: {@code null} returns open and closed budgets
	 * @param name   optional filter: part of the name, ignoring case and accents; blank = none
	 */
	public Page<BudgetResponse> list(Boolean active, String name, Pageable pageable) {
		String search = name == null || name.isBlank() ? null : name.strip();
		Decimals decimals = configurationService.decimals();
		Map<Long, Category> categories = loadCategories();
		return budgetRepository.search(currentUser.id(), active, search, pageable)
				.map(budget -> toResponse(budget, categories, decimals::roundAmount, decimals::roundRate, decimals));
	}

	public BudgetResponse get(Long id) {
		return toResponse(find(id));
	}

	/**
	 * Compares the budget to what was received and spent in one period: a week, month or year from
	 * {@code startDate}. A refund (inflow) lowers what was spent, and an outflow what was received.
	 *
	 * @param includeProjected {@code true} = also the planned ({@code PROJECTED}) transactions
	 */
	public BudgetProgressResponse progress(Long id, LocalDate startDate, boolean includeProjected) {
		Budget budget = find(id);
		LocalDate endDate = endDate(budget.getPeriod(), startDate);
		Map<Long, Category> allCategories = loadCategories();
		Map<Long, BigDecimal> spentByCategory = spentByBudgetedCategory(budget, allCategories,
				budgetRepository.findSpending(currentUser.id(), startDate, endDate, includeProjected));
		Function<BudgetCategory, BigDecimal> actual = budgetCategory -> actual(budgetCategory, spentByCategory);
		Decimals decimals = configurationService.decimals();
		List<BudgetCategoryProgressResponse> categories = budget.getCategories().stream()
				.sorted(byFullName(allCategories))
				.map(budgetCategory -> {
					BigDecimal planned = planned(budgetCategory);
					BigDecimal done = actual.apply(budgetCategory);
					return budgetMapper.toCategoryProgress(budgetCategory, fullName(budgetCategory, allCategories),
							decimals.roundAmount(budgetCategory.getAmount()), decimals.roundAmount(planned),
							decimals.roundAmount(done), decimals.roundAmount(planned.subtract(done)),
							status(planned, done));
				})
				.toList();
		BudgetBalanceResponse balance = new BudgetBalanceResponse(
				decimals.roundAmount(balance(budget, BudgetService::planned)),
				decimals.roundAmount(balance(budget, actual)));
		return budgetMapper.toProgress(budget, startDate, endDate,
				totalProgress(budget, TransactionType.INFLOW, actual, decimals),
				totalProgress(budget, TransactionType.OUTFLOW, actual, decimals), balance, categories);
	}

	@Transactional
	public BudgetResponse create(BudgetCreateRequest request) {
		Currency baseCurrency = configurationService.baseCurrency();
		if (budgetRepository.existsByUserIdAndName(currentUser.id(), request.name())) {
			throw nameTaken(request.name());
		}
		Budget budget = budgetMapper.toEntity(request);
		budget.setUserId(currentUser.id());
		budget.setActive(true);
		setCategories(budget, request.categories(), baseCurrency);
		Budget saved = budgetRepository.save(budget);
		log.info("Budget created: id={}", saved.getId());
		return toResponse(saved);
	}

	@Transactional
	public BudgetResponse update(Long id, BudgetUpdateRequest request) {
		Budget budget = find(id);
		checkVersion(budget, request.version());
		if (budgetRepository.existsByUserIdAndNameAndIdNot(currentUser.id(), request.name(), id)) {
			throw nameTaken(request.name());
		}
		setCategories(budget, request.categories(), configurationService.baseCurrency());
		budgetMapper.update(request, budget);
		budget.touch();
		BudgetResponse response = save(budget);
		log.info("Budget updated: id={}", id);
		return response;
	}

	@Transactional
	public BudgetResponse changeActive(Long id, BudgetActiveRequest request) {
		Budget budget = find(id);
		checkVersion(budget, request.version());
		budget.setActive(request.active());
		BudgetResponse response = save(budget);
		log.info("Budget {}: id={}", request.active() ? "reopened" : "closed", id);
		return response;
	}

	private Budget find(Long id) {
		return budgetRepository.findByIdAndUserId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Budget", id));
	}

	/** The client must send the version it loaded; otherwise someone changed it meanwhile. */
	private static void checkVersion(Budget budget, long requestVersion) {
		if (budget.getVersion() != requestVersion) {
			throw new ObjectOptimisticLockingFailureException(Budget.class, budget.getId());
		}
	}

	private static BusinessRuleException nameTaken(String name) {
		return new BusinessRuleException("budget.nameTaken", "A budget with this name already exists: " + name,
				Map.of("name", name));
	}

	/** Replaces the budget's categories, keeping the rows of those that stay. */
	private void setCategories(Budget budget, List<BudgetCategoryRequest> requests, Currency baseCurrency) {
		Map<Long, Category> categories = loadCategories();
		// A few global rows: one query for all the categories.
		Map<String, Currency> currencies = currencyRepository.findAll().stream()
				.collect(Collectors.toMap(Currency::getCode, Function.identity()));
		Map<Long, BudgetCategory> current = budget.getCategories().stream()
				.collect(Collectors.toMap(budgetCategory -> budgetCategory.getCategory().getId(),
						Function.identity()));
		checkCategories(requests, categories, current.keySet());
		Set<Long> requestedIds = requests.stream().map(BudgetCategoryRequest::categoryId).collect(Collectors.toSet());
		budget.getCategories()
				.removeIf(budgetCategory -> !requestedIds.contains(budgetCategory.getCategory().getId()));
		for (BudgetCategoryRequest request : requests) {
			BudgetCategory budgetCategory = current.get(request.categoryId());
			if (budgetCategory == null) {
				budgetCategory = new BudgetCategory();
				budgetCategory.setBudget(budget);
				budgetCategory.setCategory(categories.get(request.categoryId()));
				budget.getCategories().add(budgetCategory);
			}
			budgetCategory.setType(request.type());
			budgetCategory.setCurrency(currency(request, currencies));
			// The columns' scale (validation allows no more decimals), as when they are read back.
			budgetCategory.setAmount(request.amount().setScale(Decimals.MAX_AMOUNT));
			budgetCategory.setExchangeRate(exchangeRate(request, baseCurrency).setScale(Decimals.MAX_RATE));
		}
	}

	private static Currency currency(BudgetCategoryRequest request, Map<String, Currency> currencies) {
		Currency currency = currencies.get(request.currencyCode());
		if (currency == null) {
			throw new BusinessRuleException("currency.unknown", "Unknown currency: " + request.currencyCode(),
					Map.of("currencyCode", request.currencyCode()));
		}
		return currency;
	}

	/** 1 in the base currency, whatever was sent; otherwise the client's, which is required. */
	private static BigDecimal exchangeRate(BudgetCategoryRequest request, Currency baseCurrency) {
		if (baseCurrency.getCode().equals(request.currencyCode())) {
			return BigDecimal.ONE;
		}
		if (request.exchangeRate() == null) {
			throw new BusinessRuleException("budget.exchangeRateRequired",
					"The exchange rate is required for category " + request.categoryId() + " in "
							+ request.currencyCode(),
					Map.of("categoryId", request.categoryId(), "currencyCode", request.currencyCode()));
		}
		return request.exchangeRate();
	}

	private static void checkCategories(List<BudgetCategoryRequest> requests, Map<Long, Category> categories,
			Set<Long> currentIds) {
		Set<Long> ids = new HashSet<>();
		for (BudgetCategoryRequest request : requests) {
			Long id = request.categoryId();
			Category category = categories.get(id);
			if (category == null) {
				throw new BusinessRuleException("category.unknown", "Unknown category: " + id,
						Map.of("categoryId", id));
			}
			if (!category.isActive() && !currentIds.contains(id)) {
				throw new BusinessRuleException("category.inactive", "The category is closed: " + id,
						Map.of("categoryId", id));
			}
			if (!ids.add(id)) {
				throw new BusinessRuleException("budget.categoryRepeated",
						"The category is more than once in the budget: " + id, Map.of("categoryId", id));
			}
		}
		for (Long id : ids) {
			Long ancestorId = nearestIn(ids, categories.get(id).getParent(), categories);
			if (ancestorId != null) {
				throw new BusinessRuleException("budget.categoryOverlap",
						"Category " + id + " is already covered by its ancestor " + ancestorId,
						Map.of("categoryId", id, "ancestorId", ancestorId));
			}
		}
	}

	/** Each category's spending goes to the nearest budgeted one, itself or an ancestor, if any. */
	private Map<Long, BigDecimal> spentByBudgetedCategory(Budget budget, Map<Long, Category> categories,
			List<CategorySpending> spending) {
		Set<Long> budgetedIds = budget.getCategories().stream()
				.map(budgetCategory -> budgetCategory.getCategory().getId())
				.collect(Collectors.toSet());
		Map<Long, BigDecimal> spent = new HashMap<>();
		for (CategorySpending row : spending) {
			Long budgetedId = nearestIn(budgetedIds, categories.get(row.getCategoryId()), categories);
			if (budgetedId != null) {
				spent.merge(budgetedId, row.getSpent(), BigDecimal::add);
			}
		}
		return spent;
	}

	/** Walks up from {@code category} (included) to the first one in {@code ids}; {@code null} if none. */
	private static Long nearestIn(Set<Long> ids, Category category, Map<Long, Category> categories) {
		Category current = category;
		while (current != null && !ids.contains(current.getId())) {
			Category parent = current.getParent();
			current = parent == null ? null : categories.get(parent.getId());
		}
		return current == null ? null : current.getId();
	}

	/** Compares level by level from the root, so the categories of the same parent are together. */
	private static Comparator<BudgetCategory> byFullName(Map<Long, Category> categories) {
		return (first, second) -> {
			List<String> firstNames = names(first, categories);
			List<String> secondNames = names(second, categories);
			for (int level = 0; level < Math.min(firstNames.size(), secondNames.size()); level++) {
				int comparison = NAME_ORDER.compare(firstNames.get(level), secondNames.get(level));
				if (comparison != 0) {
					return comparison;
				}
			}
			return Integer.compare(firstNames.size(), secondNames.size());
		};
	}

	private static String fullName(BudgetCategory budgetCategory, Map<Long, Category> categories) {
		return String.join(" > ", names(budgetCategory, categories));
	}

	/** The names from the root to the category. */
	private static List<String> names(BudgetCategory budgetCategory, Map<Long, Category> categories) {
		LinkedList<String> names = new LinkedList<>();
		Category current = budgetCategory.getCategory();
		while (current != null) {
			names.addFirst(current.getName());
			Category parent = current.getParent();
			current = parent == null ? null : categories.get(parent.getId());
		}
		return names;
	}

	private Map<Long, Category> loadCategories() {
		return categoryRepository.findByUserId(currentUser.id()).stream()
				.collect(Collectors.toMap(Category::getId, Function.identity()));
	}

	/** The planned amount in the base currency, with all its decimals. */
	private static BigDecimal planned(BudgetCategory budgetCategory) {
		return budgetCategory.getAmount().multiply(budgetCategory.getExchangeRate());
	}

	/** What was spent in the category or, for an {@code INFLOW}, received: the opposite sign. */
	private static BigDecimal actual(BudgetCategory budgetCategory, Map<Long, BigDecimal> spentByCategory) {
		BigDecimal spent = spentByCategory.getOrDefault(budgetCategory.getCategory().getId(), BigDecimal.ZERO);
		return budgetCategory.getType() == TransactionType.INFLOW ? spent.negate() : spent;
	}

	/** {@code null} when the budget has no categories of this type. */
	private static BudgetTotalResponse totalProgress(Budget budget, TransactionType type,
			Function<BudgetCategory, BigDecimal> actual, Decimals decimals) {
		if (budget.getCategories().stream().noneMatch(budgetCategory -> budgetCategory.getType() == type)) {
			return null;
		}
		BigDecimal planned = total(budget, type, BudgetService::planned);
		BigDecimal done = total(budget, type, actual);
		return new BudgetTotalResponse(decimals.roundAmount(planned), decimals.roundAmount(done),
				decimals.roundAmount(planned.subtract(done)), status(planned, done));
	}

	private static LocalDate endDate(BudgetPeriod period, LocalDate startDate) {
		LocalDate next = switch (period) {
			case WEEKLY -> startDate.plusWeeks(1);
			case MONTHLY -> startDate.plusMonths(1);
			case YEARLY -> startDate.plusYears(1);
		};
		return next.minusDays(1);
	}

	/**
	 * Converted amounts have more decimals than any amount the user writes: without the rounding,
	 * {@code AT} would almost never happen.
	 */
	private static BudgetStatus status(BigDecimal planned, BigDecimal actual) {
		int comparison = actual.setScale(Decimals.MAX_AMOUNT, RoundingMode.HALF_UP)
				.compareTo(planned.setScale(Decimals.MAX_AMOUNT, RoundingMode.HALF_UP));
		if (comparison == 0) {
			return BudgetStatus.AT;
		}
		return comparison < 0 ? BudgetStatus.UNDER : BudgetStatus.OVER;
	}

	/** Flushes so the response carries the new version. */
	private BudgetResponse save(Budget budget) {
		return toResponse(budgetRepository.saveAndFlush(budget));
	}

	/** A single budget: the planned amounts and rates exactly as stored, since the client edits them. */
	private BudgetResponse toResponse(Budget budget) {
		return toResponse(budget, loadCategories(), UnaryOperator.identity(), UnaryOperator.identity(),
				configurationService.decimals());
	}

	private BudgetResponse toResponse(Budget budget, Map<Long, Category> allCategories,
			UnaryOperator<BigDecimal> amount, UnaryOperator<BigDecimal> rate, Decimals decimals) {
		List<BudgetCategoryResponse> categories = budget.getCategories().stream()
				.sorted(byFullName(allCategories))
				.map(budgetCategory -> budgetMapper.toCategoryResponse(budgetCategory,
						fullName(budgetCategory, allCategories),
						amount.apply(budgetCategory.getAmount()), rate.apply(budgetCategory.getExchangeRate()),
						decimals.roundAmount(planned(budgetCategory))))
				.toList();
		return budgetMapper.toResponse(budget,
				decimals.roundAmount(total(budget, TransactionType.INFLOW, BudgetService::planned)),
				decimals.roundAmount(total(budget, TransactionType.OUTFLOW, BudgetService::planned)),
				decimals.roundAmount(balance(budget, BudgetService::planned)), categories);
	}

	/** The sum of {@code amount} (planned or actual, in the base currency) in the categories of one type. */
	private static BigDecimal total(Budget budget, TransactionType type,
			Function<BudgetCategory, BigDecimal> amount) {
		return budget.getCategories().stream()
				.filter(budgetCategory -> budgetCategory.getType() == type)
				.map(amount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/** What is left: money in - money out. */
	private static BigDecimal balance(Budget budget, Function<BudgetCategory, BigDecimal> amount) {
		return total(budget, TransactionType.INFLOW, amount).subtract(total(budget, TransactionType.OUTFLOW, amount));
	}
}
