package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.response.CategoryExpensesResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.ExpensesByCategoryResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.CurrencyMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.CategorySpending;
import com.shk.mybudget.repository.TransactionRepository;

/** The tree of every test: Food (1) > Out (2) > Tips (3); Food (1) > groceries (4); Car (5, closed). */
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
	private static final LocalDate TO = LocalDate.of(2026, 12, 31);
	private static final CurrencyResponse CRC = new CurrencyResponse("CRC", "Colón", "₡");
	private static final CurrencyResponse USD = new CurrencyResponse("USD", "Dollar", "$");

	private final Currency baseCurrency = new Currency();
	private final Currency accountCurrency = new Currency();

	@Mock
	private TransactionRepository transactionRepository;
	@Mock
	private AccountRepository accountRepository;
	@Mock
	private CategoryRepository categoryRepository;
	@Mock
	private CurrencyMapper currencyMapper;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private ReportService service;

	@BeforeEach
	void setUp() {
		Category food = category(1L, "Food", null);
		Category out = category(2L, "Out", food);
		Category car = category(5L, "Car", null);
		car.setActive(false);
		// Not every test reaches these.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 6));
		lenient().when(configurationService.baseCurrency()).thenReturn(baseCurrency);
		lenient().when(currencyMapper.toResponse(baseCurrency)).thenReturn(CRC);
		lenient().when(currencyMapper.toResponse(accountCurrency)).thenReturn(USD);
		lenient().when(categoryRepository.findByUserId(USER_ID)).thenReturn(
				List.of(food, out, category(3L, "Tips", out), category(4L, "groceries", food), car));
	}

	@Test
	void everyLevelHasItsOwnTotalWithItsDescendants() {
		List<CategorySpending> rows = List.of(row(1L, "10"), row(2L, "20"), row(3L, "5"), row(4L, "30"),
				row(5L, "7"), row(null, "3"));
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, false)).thenReturn(rows);

		ExpensesByCategoryResponse report = service.expensesByCategory(FROM, TO, null, false, false);

		assertThat(report).isEqualTo(new ExpensesByCategoryResponse(FROM, TO, CRC, new BigDecimal("75.00"),
				new BigDecimal("3.00"),
				List.of(new CategoryExpensesResponse(5L, "Car", false, new BigDecimal("7.00"), List.of()),
						new CategoryExpensesResponse(1L, "Food", true, new BigDecimal("65.00"), List.of(
								new CategoryExpensesResponse(4L, "groceries", true, new BigDecimal("30.00"), List.of()),
								new CategoryExpensesResponse(2L, "Out", true, new BigDecimal("25.00"), List.of(
										new CategoryExpensesResponse(3L, "Tips", true, new BigDecimal("5.00"),
												List.of()))))))));
	}

	@Test
	void parentsOfACategoryWithExpensesAreShownAndTheRestLeftOut() {
		List<CategorySpending> rows = List.of(row(3L, "5"));
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, false)).thenReturn(rows);

		ExpensesByCategoryResponse report = service.expensesByCategory(FROM, TO, null, false, false);

		assertThat(report.uncategorized()).isNull();
		assertThat(report.categories()).extracting(CategoryExpensesResponse::name).containsExactly("Food");
		CategoryExpensesResponse food = report.categories().getFirst();
		assertThat(food.spent()).isEqualTo(new BigDecimal("5.00"));
		assertThat(food.children()).extracting(CategoryExpensesResponse::name).containsExactly("Out");
	}

	@Test
	void amountsAreAddedBeforeRounding() {
		List<CategorySpending> rows = List.of(row(1L, "0.004"), row(2L, "0.004"));
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, false)).thenReturn(rows);

		ExpensesByCategoryResponse report = service.expensesByCategory(FROM, TO, null, false, false);

		assertThat(report.total()).isEqualTo(new BigDecimal("0.01"));
		assertThat(report.categories().getFirst().spent()).isEqualTo(new BigDecimal("0.01"));
		assertThat(report.categories().getFirst().children().getFirst().spent()).isEqualTo(new BigDecimal("0.00"));
	}

	@Test
	void withoutExpensesTheTotalIsZero() {
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, false)).thenReturn(List.of());

		ExpensesByCategoryResponse report = service.expensesByCategory(FROM, TO, null, false, false);

		assertThat(report.total()).isEqualTo(new BigDecimal("0.00"));
		assertThat(report.categories()).isEmpty();
	}

	@Test
	void oneAccountIsInItsOwnCurrencyAndPassesTheFilters() {
		Account account = new Account();
		account.setCurrency(accountCurrency);
		when(accountRepository.findByIdAndUserId(8L, USER_ID)).thenReturn(Optional.of(account));

		ExpensesByCategoryResponse report = service.expensesByCategory(FROM, TO, 8L, true, false);

		assertThat(report.currency()).isEqualTo(USD);
		verify(transactionRepository).findExpenses(USER_ID, 8L, FROM, TO, true, false);
	}

	@Test
	void aClosedAccountCanBeAskedForByItsId() {
		Account account = new Account();
		account.setCurrency(accountCurrency);
		account.setActive(false);
		when(accountRepository.findByIdAndUserId(8L, USER_ID)).thenReturn(Optional.of(account));
		List<CategorySpending> rows = List.of(row(1L, "10"));
		when(transactionRepository.findExpenses(USER_ID, 8L, FROM, TO, false, false)).thenReturn(rows);

		assertThat(service.expensesByCategory(FROM, TO, 8L, false, false).total()).isEqualTo(new BigDecimal("10.00"));
	}

	@Test
	void closedAccountsCountOnlyWhenAskedFor() {
		List<CategorySpending> open = List.of(row(1L, "10"));
		List<CategorySpending> all = List.of(row(1L, "25"));
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, false)).thenReturn(open);
		when(transactionRepository.findExpenses(USER_ID, null, FROM, TO, false, true)).thenReturn(all);

		assertThat(service.expensesByCategory(FROM, TO, null, false, false).total())
				.isEqualTo(new BigDecimal("10.00"));
		assertThat(service.expensesByCategory(FROM, TO, null, false, true).total()).isEqualTo(new BigDecimal("25.00"));
	}

	@Test
	void unknownOrOtherUsersAccountThrowsNotFound() {
		when(accountRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.expensesByCategory(FROM, TO, 9L, false, false))
				.isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(transactionRepository);
	}

	@Test
	void allAccountsNeedTheBaseCurrency() {
		when(configurationService.baseCurrency())
				.thenThrow(new BusinessRuleException("configuration.baseCurrencyMissing", "Missing", Map.of()));

		assertThatThrownBy(() -> service.expensesByCategory(FROM, TO, null, false, false))
				.isInstanceOf(BusinessRuleException.class);
		verifyNoInteractions(transactionRepository);
	}

	private static CategorySpending row(Long categoryId, String spent) {
		CategorySpending row = mock(CategorySpending.class);
		when(row.getCategoryId()).thenReturn(categoryId);
		when(row.getSpent()).thenReturn(new BigDecimal(spent));
		return row;
	}

	private static Category category(Long id, String name, Category parent) {
		Category category = new Category();
		category.setId(id);
		category.setName(name);
		category.setParent(parent);
		return category;
	}
}
