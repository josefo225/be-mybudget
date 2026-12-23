package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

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
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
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

/** The tree of every test: Food (1) > Out (2) > Tips (3); Food (1) > Groceries (4); Car (5). */
@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final Pageable PAGEABLE = PageRequest.of(0, 20);
	private static final LocalDate START = LocalDate.of(2026, 12, 1);
	private static final LocalDate END = LocalDate.of(2026, 12, 31);

	private static final Currency CRC = currency("CRC");
	private static final Currency USD = currency("USD");
	private static final CurrencyResponse CRC_RESPONSE = new CurrencyResponse("CRC", null, null);

	private final Category food = category(1L, "Food", null);
	private final Category out = category(2L, "Out", food);
	private final Category tips = category(3L, "Tips", out);
	private final Category groceries = category(4L, "Groceries", food);
	private final Category car = category(5L, "Car", null);

	@Mock
	private BudgetRepository budgetRepository;
	@Mock
	private CategoryRepository categoryRepository;
	@Mock
	private CurrencyRepository currencyRepository;
	@Mock
	private BudgetMapper budgetMapper;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private BudgetService service;

	@BeforeEach
	void setUp() {
		// Not every test reaches these. The mapper only gathers what the service gives it.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.baseCurrency()).thenReturn(CRC);
		lenient().when(currencyRepository.findAll()).thenReturn(List.of(CRC, USD));
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 6));
		lenient().when(categoryRepository.findByUserId(USER_ID))
				.thenReturn(List.of(food, out, tips, groceries, car));
		lenient().when(budgetRepository.save(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(budgetRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(budgetMapper.toCategoryResponse(any(), any(), any(), any(), any())).thenAnswer(
				call -> new BudgetCategoryResponse(summary(call.getArgument(0)), call.getArgument(1),
						call.<BudgetCategory>getArgument(0).getType(), currencyResponse(call.getArgument(0)),
						call.getArgument(2), call.getArgument(3), call.getArgument(4)));
		lenient().when(budgetMapper.toResponse(any(), any(), any(), any(), any())).thenAnswer(
				call -> new BudgetResponse(1L, "Home", BudgetPeriod.MONTHLY, true, 0, call.getArgument(1), call.getArgument(2), call.getArgument(3),
				call.getArgument(4)));
		lenient().when(budgetMapper.toCategoryProgress(any(), any(), any(), any(), any(), any(), any()))
				.thenAnswer(call -> new BudgetCategoryProgressResponse(summary(call.getArgument(0)), call.getArgument(1),
						call.<BudgetCategory>getArgument(0).getType(), currencyResponse(call.getArgument(0)),
						call.getArgument(2), call.getArgument(3), call.getArgument(4), call.getArgument(5),
						call.getArgument(6)));
		lenient().when(budgetMapper.toProgress(any(), any(), any(), any(), any(), any(), any()))
				.thenAnswer(call -> new BudgetProgressResponse(1L, "Home", BudgetPeriod.MONTHLY, call.getArgument(1),
						call.getArgument(2), call.getArgument(3), call.getArgument(4), call.getArgument(5),
						call.getArgument(6)));
	}

	@Test
	void listRoundsAmountsAndTheExactTotalAndSortsCategoriesByName() {
		Budget budget = budget(Map.of(food, "10.0050", car, "20.0040"));
		when(budgetRepository.search(USER_ID, false, "ho", PAGEABLE)).thenReturn(new PageImpl<>(List.of(budget)));

		BudgetResponse response = service.list(false, " ho ", PAGEABLE).getContent().getFirst();

		assertThat(response.totalOutflow()).isEqualTo(new BigDecimal("30.01"));
		assertThat(response.categories()).extracting(row -> row.category().name(), BudgetCategoryResponse::amount)
				.containsExactly(tuple("Car", new BigDecimal("20.00")), tuple("Food", new BigDecimal("10.01")));
	}

	/** Level by level, not as one text: the children of "Food" are before those of "Food court". */
	@Test
	void categoriesAreSortedByTheirFullName() {
		Category tea = category(6L, "Tea", food);
		Category foodCourt = category(7L, "Food court", null);
		Category bar = category(8L, "Bar", foodCourt);
		Category water = category(9L, "Água", null);
		Category bike = category(10L, "bike", null);
		Category zoo = category(11L, "Zoo", null);
		when(categoryRepository.findByUserId(USER_ID))
				.thenReturn(List.of(food, out, tips, groceries, car, tea, foodCourt, bar, water, bike, zoo));
		stored(budget(Map.of(zoo, "1", tea, "1", bar, "1", car, "1", tips, "1", water, "1", groceries, "1", bike, "1")));
		String[] expected = { "Água", "bike", "Car", "Food > Groceries", "Food > Out > Tips", "Food > Tea",
				"Food court > Bar", "Zoo" };

		assertThat(service.get(1L).categories()).extracting(BudgetCategoryResponse::fullName)
				.containsExactly(expected);
		assertThat(service.progress(1L, START, false).categories())
				.extracting(BudgetCategoryProgressResponse::fullName).containsExactly(expected);
	}

	/** Possible after moving a category under another one of the same budget. */
	@Test
	void aParentIsBeforeItsChildren() {
		stored(budget(Map.of(tips, "1", out, "1", food, "1")));

		assertThat(service.get(1L).categories()).extracting(BudgetCategoryResponse::fullName)
				.containsExactly("Food", "Food > Out", "Food > Out > Tips");
	}

	@Test
	void listWithBlankNameDoesNotFilterByName() {
		when(budgetRepository.search(USER_ID, null, null, PAGEABLE)).thenReturn(Page.empty());

		assertThat(service.list(null, "  ", PAGEABLE).getContent()).isEmpty();
	}

	@Test
	void getReturnsExactAmounts() {
		stored(budget(Map.of(food, "10.0050")));

		BudgetResponse response = service.get(1L);

		assertThat(response.categories().getFirst().amount()).isEqualTo(new BigDecimal("10.0050"));
		assertThat(response.totalOutflow()).isEqualTo(new BigDecimal("10.01"));
	}

	@Test
	void unknownOrOtherUsersBudgetThrowsNotFound() {
		when(budgetRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> service.progress(9L, START, false)).isInstanceOf(ResourceNotFoundException.class);
		verify(budgetRepository, never()).findSpending(any(), any(), any(), anyBoolean());
	}

	@Test
	void progressAddsDescendantsAndLeavesOutOtherCategories() {
		stored(budget(Map.of(food, "100.0000")));
		spending(Map.of(1L, "10", 3L, "20.005", 4L, "30", 5L, "999"));

		BudgetProgressResponse progress = service.progress(1L, START, false);

		assertThat(progress.categories()).containsExactly(new BudgetCategoryProgressResponse(
				new CategorySummaryResponse(1L, "Food"), "Food", TransactionType.OUTFLOW, CRC_RESPONSE,
				new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("60.01"),
				new BigDecimal("40.00"), BudgetStatus.UNDER));
		assertThat(progress.outflow().actual()).isEqualTo(new BigDecimal("60.01"));
		assertThat(progress.startDate()).isEqualTo(START);
		assertThat(progress.endDate()).isEqualTo(END);
	}

	@Test
	void progressTotalsAddEveryCategoryAndOneWithoutSpendingIsZero() {
		stored(budget(Map.of(food, "100.0000", car, "50.0000")));
		spending(Map.of(4L, "160"));

		BudgetProgressResponse progress = service.progress(1L, START, false);

		assertThat(progress.categories())
				.extracting(row -> row.category().name(), BudgetCategoryProgressResponse::actual,
						BudgetCategoryProgressResponse::status)
				.containsExactly(tuple("Car", new BigDecimal("0.00"), BudgetStatus.UNDER),
						tuple("Food", new BigDecimal("160.00"), BudgetStatus.OVER));
		assertThat(progress.outflow().planned()).isEqualTo(new BigDecimal("150.00"));
		assertThat(progress.outflow().actual()).isEqualTo(new BigDecimal("160.00"));
		assertThat(progress.outflow().remaining()).isEqualTo(new BigDecimal("-10.00"));
		assertThat(progress.outflow().status()).isEqualTo(BudgetStatus.OVER);
	}

	@Test
	void moneyInIsReceivedAndHasItsOwnTotalAndTheBalance() {
		stored(inflow(budget(Map.of(food, "100.0000", car, "300.0000")), car));
		spending(Map.of(1L, "80", 5L, "-350.005"));

		BudgetProgressResponse progress = service.progress(1L, START, false);

		assertThat(progress.categories().getFirst()).isEqualTo(new BudgetCategoryProgressResponse(
				new CategorySummaryResponse(5L, "Car"), "Car", TransactionType.INFLOW, CRC_RESPONSE,
				new BigDecimal("300.00"), new BigDecimal("300.00"), new BigDecimal("350.01"), new BigDecimal("-50.01"), BudgetStatus.OVER));
		assertThat(progress.inflow()).isEqualTo(new BudgetTotalResponse(new BigDecimal("300.00"),
				new BigDecimal("350.01"), new BigDecimal("-50.01"), BudgetStatus.OVER));
		assertThat(progress.outflow()).isEqualTo(new BudgetTotalResponse(new BigDecimal("100.00"),
				new BigDecimal("80.00"), new BigDecimal("20.00"), BudgetStatus.UNDER));
		assertThat(progress.balance())
				.isEqualTo(new BudgetBalanceResponse(new BigDecimal("200.00"), new BigDecimal("270.01")));
	}

	@Test
	void aTypeWithoutCategoriesHasNoTotal() {
		stored(budget(Map.of(food, "100.0000")));
		spending(Map.of(1L, "80"));

		BudgetProgressResponse expenses = service.progress(1L, START, false);

		assertThat(expenses.inflow()).isNull();
		assertThat(expenses.balance())
				.isEqualTo(new BudgetBalanceResponse(new BigDecimal("-100.00"), new BigDecimal("-80.00")));

		stored(inflow(budget(Map.of(food, "100.0000")), food));

		BudgetProgressResponse income = service.progress(1L, START, false);

		assertThat(income.outflow()).isNull();
		// More went out than came in.
		assertThat(income.inflow().actual()).isEqualTo(new BigDecimal("-80.00"));
		assertThat(income.inflow().status()).isEqualTo(BudgetStatus.UNDER);
	}

	@Test
	void responseHasATotalPerTypeAndTheBalance() {
		stored(inflow(budget(Map.of(food, "100.0000", car, "300.0000")), car));

		BudgetResponse response = service.get(1L);

		assertThat(response.totalInflow()).isEqualTo(new BigDecimal("300.00"));
		assertThat(response.totalOutflow()).isEqualTo(new BigDecimal("100.00"));
		assertThat(response.balance()).isEqualTo(new BigDecimal("200.00"));
	}

	/** Two children of the same parent, each in its own currency. */
	@Test
	void anotherCurrencyIsComparedAndAddedInTheBaseCurrency() {
		stored(dollars(budget(Map.of(out, "40.0000", groceries, "1000.0000")), out, "510.255000"));
		spending(Map.of(2L, "20410.2", 4L, "900"));

		BudgetProgressResponse progress = service.progress(1L, START, false);

		assertThat(progress.categories()).containsExactly(
				new BudgetCategoryProgressResponse(new CategorySummaryResponse(4L, "Groceries"), "Food > Groceries",
						TransactionType.OUTFLOW, CRC_RESPONSE, new BigDecimal("1000.00"), new BigDecimal("1000.00"),
						new BigDecimal("900.00"), new BigDecimal("100.00"), BudgetStatus.UNDER),
				new BudgetCategoryProgressResponse(new CategorySummaryResponse(2L, "Out"), "Food > Out",
						TransactionType.OUTFLOW,
						new CurrencyResponse("USD", null, null), new BigDecimal("40.00"), new BigDecimal("20410.20"),
						new BigDecimal("20410.20"), new BigDecimal("0.00"), BudgetStatus.AT));
		assertThat(progress.outflow().planned()).isEqualTo(new BigDecimal("21410.20"));
		assertThat(progress.balance().planned()).isEqualTo(new BigDecimal("-21410.20"));
	}

	@Test
	void statusRoundsTheConvertedPlanToo() {
		// 0.0333 * 510.123456 = 16.9871110848
		stored(dollars(budget(Map.of(food, "0.0333")), food, "510.123456"));
		spending(Map.of(1L, "16.9871"));

		assertThat(service.progress(1L, START, false).outflow().status()).isEqualTo(BudgetStatus.AT);
	}

	@Test
	void aSingleBudgetHasTheExactAmountAndRateAndTheListRoundsThem() {
		Budget budget = dollars(budget(Map.of(food, "10.0050")), food, "510.123456");
		stored(budget);
		when(configurationService.decimals()).thenReturn(new Decimals(2, 3));
		when(budgetRepository.search(USER_ID, null, null, PAGEABLE)).thenReturn(new PageImpl<>(List.of(budget)));

		BudgetCategoryResponse single = service.get(1L).categories().getFirst();
		BudgetCategoryResponse listed = service.list(null, null, PAGEABLE).getContent().getFirst().categories()
				.getFirst();

		assertThat(single.amount()).isEqualTo(new BigDecimal("10.0050"));
		assertThat(single.exchangeRate()).isEqualTo(new BigDecimal("510.123456"));
		assertThat(listed.amount()).isEqualTo(new BigDecimal("10.01"));
		assertThat(listed.exchangeRate()).isEqualTo(new BigDecimal("510.123"));
		// Converted before rounding: 10.005 * 510.123456 = 5103.78517728
		assertThat(single.baseAmount()).isEqualTo(new BigDecimal("5103.79"));
		assertThat(listed.baseAmount()).isEqualTo(new BigDecimal("5103.79"));
	}

	/** Possible when Out was moved under Food after the budget was saved. */
	@Test
	void progressCountsSpendingOnceInTheNearestBudgetedCategory() {
		stored(budget(Map.of(food, "100.0000", out, "50.0000")));
		spending(Map.of(3L, "20", 4L, "30"));

		BudgetProgressResponse progress = service.progress(1L, START, false);

		assertThat(progress.categories())
				.extracting(row -> row.category().name(), BudgetCategoryProgressResponse::actual)
				.containsExactly(tuple("Food", new BigDecimal("30.00")), tuple("Out", new BigDecimal("20.00")));
		assertThat(progress.outflow().actual()).isEqualTo(new BigDecimal("50.00"));
	}

	@ParameterizedTest
	@CsvSource({ "99.9999, UNDER", "100.00004, AT", "99.99995, AT", "100.0001, OVER", "-5, UNDER" })
	void statusComparesWithFourDecimals(String spent, BudgetStatus expected) {
		stored(budget(Map.of(food, "100.0000")));
		spending(Map.of(1L, spent));

		assertThat(service.progress(1L, START, false).outflow().status()).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
			"WEEKLY, 2026-12-28, 2027-01-03",
			"MONTHLY, 2026-01-15, 2026-02-14",
			"MONTHLY, 2026-01-31, 2026-02-27",
			"YEARLY, 2026-03-01, 2027-02-28" })
	void progressEndsTheDayBeforeTheNextPeriod(BudgetPeriod period, LocalDate start, LocalDate end) {
		Budget budget = budget(Map.of(food, "100.0000"));
		budget.setPeriod(period);
		stored(budget);

		assertThat(service.progress(1L, start, true).endDate()).isEqualTo(end);
		verify(budgetRepository).findSpending(USER_ID, start, end, true);
	}

	@Test
	void createSetsUserActiveAndCategories() {
		BudgetCreateRequest request = createRequest(item(4L, "10.5"), item(5L, TransactionType.INFLOW, "20"));
		Budget budget = new Budget();
		budget.setActive(false);
		when(budgetMapper.toEntity(request)).thenReturn(budget);

		BudgetResponse response = service.create(request);

		assertThat(budget.getUserId()).isEqualTo(USER_ID);
		assertThat(budget.isActive()).isTrue();
		assertThat(budget.getCategories())
				.extracting(BudgetCategory::getBudget, BudgetCategory::getCategory, BudgetCategory::getType,
						BudgetCategory::getAmount)
				.containsExactly(tuple(budget, groceries, TransactionType.OUTFLOW, new BigDecimal("10.5000")),
						tuple(budget, car, TransactionType.INFLOW, new BigDecimal("20.0000")));
		assertThat(response.totalOutflow()).isEqualTo(new BigDecimal("10.50"));
	}

	@Test
	void createSavesTheCurrencyAndTheRateWhichIsOneInTheBaseCurrency() {
		BudgetCreateRequest request = createRequest(dollars(4L, "40", "510.5"), new BudgetCategoryRequest(5L,
				TransactionType.OUTFLOW, "CRC", new BigDecimal("20"), new BigDecimal("3")));
		Budget budget = new Budget();
		when(budgetMapper.toEntity(request)).thenReturn(budget);

		BudgetResponse response = service.create(request);

		assertThat(budget.getCategories()).extracting(BudgetCategory::getCurrency, BudgetCategory::getExchangeRate)
				.containsExactly(tuple(USD, new BigDecimal("510.500000")), tuple(CRC, new BigDecimal("1.000000")));
		assertThat(response.totalOutflow()).isEqualTo(new BigDecimal("20440.00"));
	}

	@Test
	void createWithAnUnknownCurrencyOrWithoutItsRateThrows() {
		assertCreateFails("currency.unknown", Map.of("currencyCode", "EUR"), new BudgetCategoryRequest(1L,
				TransactionType.OUTFLOW, "EUR", BigDecimal.ONE, BigDecimal.ONE));
		assertCreateFails("budget.exchangeRateRequired", Map.of("categoryId", 1L, "currencyCode", "USD"),
				dollars(1L, "40", null));
		verify(budgetRepository, never()).save(any());
	}

	@Test
	void createWithoutBaseCurrencyThrows() {
		when(configurationService.baseCurrency())
				.thenThrow(new BusinessRuleException("configuration.baseCurrencyMissing", "Missing", Map.of()));

		assertRule("configuration.baseCurrencyMissing", Map.of(), () -> service.create(createRequest(item(1L, "1"))));
		verify(budgetRepository, never()).save(any());
	}

	@Test
	void createWithTakenNameThrows() {
		when(budgetRepository.existsByUserIdAndName(USER_ID, "Home")).thenReturn(true);

		assertRule("budget.nameTaken", Map.of("name", "Home"), () -> service.create(createRequest(item(1L, "1"))));
		verify(budgetRepository, never()).save(any());
	}

	@Test
	void createWithInvalidCategoriesThrows() {
		car.setActive(false);

		assertCreateFails("category.unknown", Map.of("categoryId", 9L), item(9L, "1"));
		assertCreateFails("category.inactive", Map.of("categoryId", 5L), item(5L, "1"));
		assertCreateFails("budget.categoryRepeated", Map.of("categoryId", 1L), item(1L, "1"), item(1L, "2"));
		assertCreateFails("budget.categoryOverlap", Map.of("categoryId", 2L, "ancestorId", 1L), item(1L, "1"),
				item(2L, "1"));
		// At any level, in any order.
		assertCreateFails("budget.categoryOverlap", Map.of("categoryId", 3L, "ancestorId", 1L), item(3L, "1"),
				item(1L, "1"));
		verify(budgetRepository, never()).save(any());
	}

	@Test
	void createAllowsSiblings() {
		BudgetCreateRequest request = createRequest(item(2L, "1"), item(4L, "1"));
		when(budgetMapper.toEntity(request)).thenReturn(new Budget());

		assertThat(service.create(request).categories()).hasSize(2);
	}

	@Test
	void updateReplacesCategoriesKeepingTheRowsThatStay() {
		Budget budget = budget(Map.of(food, "100.0000", car, "50.0000"));
		BudgetCategory foodRow = budget.getCategories().stream().filter(row -> row.getCategory() == food).findFirst()
				.orElseThrow();
		stored(budget);
		// Closed after it was added: it can stay.
		food.setActive(false);
		Category trips = category(6L, "Trips", null);
		when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(food, car, trips));
		BudgetUpdateRequest request = updateRequest(0L, item(1L, "80"), item(6L, "5"));

		service.update(1L, request);

		assertThat(budget.getCategories()).extracting(BudgetCategory::getCategory, BudgetCategory::getAmount)
				.containsExactly(tuple(food, new BigDecimal("80.0000")), tuple(trips, new BigDecimal("5.0000")));
		assertThat(budget.getCategories().getFirst()).isSameAs(foodRow);
		// The budget's own row changes too, so its version does.
		assertThat(budget.getUpdatedAt()).isNotNull();
		verify(budgetMapper).update(request, budget);
		verify(budgetRepository).saveAndFlush(budget);
	}

	@Test
	void updateChangesTheTypeOfACategory() {
		Budget budget = budget(Map.of(food, "100.0000"));
		BudgetCategory foodRow = budget.getCategories().getFirst();
		stored(budget);

		service.update(1L, updateRequest(0L, item(1L, TransactionType.INFLOW, "100")));

		assertThat(budget.getCategories()).containsExactly(foodRow);
		assertThat(foodRow.getType()).isEqualTo(TransactionType.INFLOW);
	}

	@Test
	void updateChangesTheCurrencyOfACategory() {
		Budget budget = budget(Map.of(food, "100.0000"));
		BudgetCategory foodRow = budget.getCategories().getFirst();
		stored(budget);

		service.update(1L, updateRequest(0L, dollars(1L, "40", "510")));
		assertThat(foodRow.getCurrency()).isSameAs(USD);
		assertThat(foodRow.getExchangeRate()).isEqualTo(new BigDecimal("510.000000"));

		service.update(1L, updateRequest(0L, item(1L, "100")));
		assertThat(foodRow.getCurrency()).isSameAs(CRC);
		assertThat(foodRow.getExchangeRate()).isEqualTo(new BigDecimal("1.000000"));
	}

	@Test
	void updateWithTakenNameOrOverlapSavesNothing() {
		stored(budget(Map.of(food, "100.0000")));
		when(budgetRepository.existsByUserIdAndNameAndIdNot(USER_ID, "Home", 1L)).thenReturn(true, false);

		assertRule("budget.nameTaken", Map.of("name", "Home"),
				() -> service.update(1L, updateRequest(0L, item(1L, "1"))));
		assertRule("budget.categoryOverlap", Map.of("categoryId", 4L, "ancestorId", 1L),
				() -> service.update(1L, updateRequest(0L, item(1L, "1"), item(4L, "1"))));
		verify(budgetRepository, never()).saveAndFlush(any());
	}

	@Test
	void staleVersionThrowsConflictAndSavesNothing() {
		stored(budget(Map.of(food, "100.0000")));

		assertThatThrownBy(() -> service.update(1L, updateRequest(3L, item(1L, "1"))))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		assertThatThrownBy(() -> service.changeActive(1L, new BudgetActiveRequest(false, 3L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(budgetRepository, never()).saveAndFlush(any());
	}

	@Test
	void changeActiveClosesAndReopens() {
		Budget budget = budget(Map.of(food, "100.0000"));
		stored(budget);

		service.changeActive(1L, new BudgetActiveRequest(false, 0L));
		assertThat(budget.isActive()).isFalse();

		service.changeActive(1L, new BudgetActiveRequest(true, 0L));
		assertThat(budget.isActive()).isTrue();
	}

	private void stored(Budget budget) {
		when(budgetRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(budget));
	}

	private void spending(Map<Long, String> spentByCategoryId) {
		List<CategorySpending> rows = spentByCategoryId.entrySet().stream().map(entry -> {
			CategorySpending row = mock(CategorySpending.class);
			lenient().when(row.getCategoryId()).thenReturn(entry.getKey());
			lenient().when(row.getSpent()).thenReturn(new BigDecimal(entry.getValue()));
			return row;
		}).toList();
		when(budgetRepository.findSpending(USER_ID, START, END, false)).thenReturn(rows);
	}

	private void assertCreateFails(String code, Map<String, Object> args, BudgetCategoryRequest... categories) {
		BudgetCreateRequest request = createRequest(categories);
		when(budgetMapper.toEntity(request)).thenReturn(new Budget());
		assertRule(code, args, () -> service.create(request));
	}

	private static void assertRule(String code, Map<String, Object> args,
			ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo(code);
			assertThat(ex.getArgs()).isEqualTo(args);
		});
	}

	private static BudgetCreateRequest createRequest(BudgetCategoryRequest... categories) {
		return new BudgetCreateRequest("Home", BudgetPeriod.MONTHLY, List.of(categories));
	}

	private static BudgetUpdateRequest updateRequest(long version, BudgetCategoryRequest... categories) {
		return new BudgetUpdateRequest("Home", BudgetPeriod.MONTHLY, List.of(categories), version);
	}

	private static BudgetCategoryRequest item(Long categoryId, String amount) {
		return item(categoryId, TransactionType.OUTFLOW, amount);
	}

	private static BudgetCategoryRequest item(Long categoryId, TransactionType type, String amount) {
		return new BudgetCategoryRequest(categoryId, type, "CRC", new BigDecimal(amount), null);
	}

	private static Budget budget(Map<Category, String> amounts) {
		Budget budget = new Budget();
		budget.setId(1L);
		budget.setName("Home");
		budget.setPeriod(BudgetPeriod.MONTHLY);
		amounts.forEach((category, amount) -> {
			BudgetCategory budgetCategory = new BudgetCategory();
			budgetCategory.setBudget(budget);
			budgetCategory.setCategory(category);
			budgetCategory.setType(TransactionType.OUTFLOW);
			budgetCategory.setCurrency(CRC);
			budgetCategory.setAmount(new BigDecimal(amount));
			budgetCategory.setExchangeRate(new BigDecimal("1.000000"));
			budget.getCategories().add(budgetCategory);
		});
		return budget;
	}

	private static BudgetCategoryRequest dollars(Long categoryId, String amount, String rate) {
		return new BudgetCategoryRequest(categoryId, TransactionType.OUTFLOW, "USD", new BigDecimal(amount),
				rate == null ? null : new BigDecimal(rate));
	}

	/** The budget with the category planned in dollars. */
	private static Budget dollars(Budget budget, Category category, String rate) {
		budget.getCategories().stream().filter(row -> row.getCategory() == category).forEach(row -> {
			row.setCurrency(USD);
			row.setExchangeRate(new BigDecimal(rate));
		});
		return budget;
	}

	private static Currency currency(String code) {
		Currency currency = new Currency();
		currency.setCode(code);
		return currency;
	}

	private static CurrencyResponse currencyResponse(BudgetCategory budgetCategory) {
		return new CurrencyResponse(budgetCategory.getCurrency().getCode(), null, null);
	}

	/** The budget with the category as money to receive. */
	private static Budget inflow(Budget budget, Category category) {
		budget.getCategories().stream().filter(row -> row.getCategory() == category)
				.forEach(row -> row.setType(TransactionType.INFLOW));
		return budget;
	}

	private static CategorySummaryResponse summary(BudgetCategory budgetCategory) {
		return new CategorySummaryResponse(budgetCategory.getCategory().getId(),
				budgetCategory.getCategory().getName());
	}

	private static Category category(Long id, String name, Category parent) {
		Category category = new Category();
		category.setId(id);
		category.setName(name);
		category.setParent(parent);
		return category;
	}
}
