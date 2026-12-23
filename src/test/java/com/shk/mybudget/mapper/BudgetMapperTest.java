package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.Budget;
import com.shk.mybudget.entity.BudgetCategory;
import com.shk.mybudget.entity.BudgetPeriod;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.TransactionType;

class BudgetMapperTest {

	private static final CategorySummaryResponse FOOD = new CategorySummaryResponse(5L, "Food");
	private static final CurrencyResponse USD = new CurrencyResponse("USD", "Dollar", "$");
	private static final BigDecimal RATE = new BigDecimal("510");
	private static final List<BudgetCategoryRequest> REQUESTS = List
			.of(new BudgetCategoryRequest(9L, TransactionType.OUTFLOW, "USD", BigDecimal.TEN, RATE));

	private final Currency currency = new Currency();
	private final CurrencyMapper currencyMapper = mock(CurrencyMapper.class);
	private final BudgetMapper mapper = new BudgetMapperImpl(currencyMapper);

	@BeforeEach
	void setUp() {
		when(currencyMapper.toResponse(currency)).thenReturn(USD);
	}

	@Test
	void toResponseMapsFieldsAndUsesTheGivenTotalsAndCategories() {
		List<BudgetCategoryResponse> categories = List.of(new BudgetCategoryResponse(FOOD, "Home > Food", TransactionType.INFLOW,
				USD, BigDecimal.TWO, RATE, BigDecimal.TEN));

		assertThat(mapper.toResponse(stored(), BigDecimal.TEN, BigDecimal.TWO, BigDecimal.ONE, categories)).isEqualTo(
				new BudgetResponse(7L, "Home", BudgetPeriod.MONTHLY, false, 4, BigDecimal.TEN, BigDecimal.TWO,
						BigDecimal.ONE, categories));
	}

	@Test
	void toCategoryResponseUsesTheGivenNumbers() {
		assertThat(mapper.toCategoryResponse(stored().getCategories().getFirst(), "Home > Food", BigDecimal.TWO, RATE,
				BigDecimal.TEN))
				.isEqualTo(new BudgetCategoryResponse(FOOD, "Home > Food", TransactionType.INFLOW, USD, BigDecimal.TWO, RATE,
						BigDecimal.TEN));
	}

	@Test
	void toProgressMapsTheBudgetAndTheGivenValues() {
		Budget budget = stored();
		LocalDate start = LocalDate.of(2026, 12, 1);
		LocalDate end = LocalDate.of(2026, 12, 31);
		BudgetCategoryProgressResponse category = mapper.toCategoryProgress(budget.getCategories().getFirst(),
				"Home > Food", new BigDecimal("5"), BigDecimal.TEN, BigDecimal.TWO, new BigDecimal("8"),
				BudgetStatus.UNDER);

		assertThat(category).isEqualTo(new BudgetCategoryProgressResponse(FOOD, "Home > Food", TransactionType.INFLOW, USD,
				new BigDecimal("5"), BigDecimal.TEN, BigDecimal.TWO, new BigDecimal("8"), BudgetStatus.UNDER));
		BudgetTotalResponse inflow = new BudgetTotalResponse(BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO,
				BudgetStatus.AT);
		BudgetBalanceResponse balance = new BudgetBalanceResponse(BigDecimal.TEN, BigDecimal.TEN);
		assertThat(mapper.toProgress(budget, start, end, inflow, null, balance, List.of(category)))
				.isEqualTo(new BudgetProgressResponse(7L, "Home", BudgetPeriod.MONTHLY, start, end, inflow, null,
						balance, List.of(category)));
	}

	@Test
	void toEntityCopiesOnlyNameAndPeriod() {
		Budget budget = mapper.toEntity(new BudgetCreateRequest("Home", BudgetPeriod.WEEKLY, REQUESTS));

		assertThat(budget.getName()).isEqualTo("Home");
		assertThat(budget.getPeriod()).isEqualTo(BudgetPeriod.WEEKLY);
		assertThat(budget.getId()).isNull();
		assertThat(budget.getUserId()).isNull();
		assertThat(budget.getCategories()).isEmpty();
	}

	@Test
	void updateNeverCopiesVersionOrCategories() {
		Budget budget = stored();
		UUID userId = budget.getUserId();

		mapper.update(new BudgetUpdateRequest("Trips", BudgetPeriod.YEARLY, REQUESTS, 1L), budget);

		assertThat(budget.getName()).isEqualTo("Trips");
		assertThat(budget.getPeriod()).isEqualTo(BudgetPeriod.YEARLY);
		assertThat(budget.getId()).isEqualTo(7L);
		assertThat(budget.getUserId()).isEqualTo(userId);
		assertThat(budget.getVersion()).isEqualTo(4);
		assertThat(budget.isActive()).isFalse();
		assertThat(budget.getCategories()).singleElement()
				.satisfies(category -> assertThat(category.getCategory().getId()).isEqualTo(5L));
	}

	private Budget stored() {
		Category food = new Category();
		food.setId(5L);
		food.setName("Food");
		Budget budget = new Budget();
		budget.setId(7L);
		budget.setUserId(UUID.randomUUID());
		budget.setName("Home");
		budget.setPeriod(BudgetPeriod.MONTHLY);
		budget.setActive(false);
		budget.setVersion(4);
		BudgetCategory budgetCategory = new BudgetCategory();
		budgetCategory.setBudget(budget);
		budgetCategory.setCategory(food);
		budgetCategory.setType(TransactionType.INFLOW);
		budgetCategory.setCurrency(currency);
		budgetCategory.setAmount(BigDecimal.ONE);
		budgetCategory.setExchangeRate(BigDecimal.ONE);
		budget.getCategories().add(budgetCategory);
		return budget;
	}
}
