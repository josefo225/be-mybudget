package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.RecurringTransactionActiveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionCreateRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSaveRequest;
import com.shk.mybudget.dto.request.RecurringTransactionSkipRequest;
import com.shk.mybudget.dto.request.RecurringTransactionUpdateRequest;
import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.response.RecurringTransactionResponse;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.RecurringTransaction;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.RecurringTransactionMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.RecurringTransactionRepository;
import com.shk.mybudget.repository.TransactionRepository;

@ExtendWith(MockitoExtension.class)
class RecurringTransactionServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID KEY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
	private static final LocalDate START = LocalDate.of(2027, 1, 15);
	private static final BigDecimal AMOUNT = new BigDecimal("500.1250");

	@Mock
	private RecurringTransactionRepository recurringTransactionRepository;
	@Mock
	private AccountRepository accountRepository;
	@Mock
	private TransactionRepository transactionRepository;
	@Mock
	private TransactionService transactionService;
	@Mock
	private RecurringTransactionMapper recurringTransactionMapper;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private RecurringTransactionService service;

	private final Account account = account();

	@BeforeEach
	void setUp() {
		// Not every test reaches these. The mapper only gathers what the service gives it.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 6));
		lenient().when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		lenient().when(recurringTransactionRepository.save(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(recurringTransactionRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(recurringTransactionMapper.toResponse(any(), any(), any())).thenAnswer(call -> {
			RecurringTransaction rule = call.getArgument(0);
			return new RecurringTransactionResponse(rule.getId(), null, rule.getDescription(), rule.getType(),
					call.getArgument(1), null, rule.getFrequency(), rule.getStartDate(), rule.getEndDate(),
					call.getArgument(2), rule.isActive(), rule.getVersion());
		});
	}

	@Test
	void listPassesTrimmedFiltersAndRoundsAmounts() {
		Pageable expected = PageRequest.of(0, 20, Sort.by("nextDate").and(Sort.by(Sort.Direction.DESC, "id")));
		when(recurringTransactionRepository.search(USER_ID, true, 1L, "rent", START, expected))
				.thenReturn(new PageImpl<>(List.of(rule())));

		Page<RecurringTransactionResponse> result = service.list(true, 1L, " rent ", START,
				PageRequest.of(0, 20, Sort.by("nextDate")));

		assertThat(result.getContent()).singleElement()
				.satisfies(response -> assertThat(response.amount()).isEqualTo(new BigDecimal("500.13")));
	}

	@Test
	void listWithBlankDescriptionDoesNotFilterByIt() {
		when(recurringTransactionRepository.search(eq(USER_ID), eq(null), eq(null), eq(null), eq(null), any()))
				.thenReturn(Page.empty());

		assertThat(service.list(null, null, "  ", null, PageRequest.of(0, 20)).getContent()).isEmpty();
	}

	@Test
	void getReturnsTheExactAmount() {
		stored(rule());

		assertThat(service.get(3L).amount()).isEqualTo(AMOUNT);
		assertThat(service.get(3L).nextDate()).isEqualTo(START);
	}

	@Test
	void unknownOrOtherUsersRuleThrowsNotFound() {
		when(recurringTransactionRepository.findByIdAndAccountUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> service.saveNext(9L, KEY, new RecurringTransactionSaveRequest(null, null, 0L)))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void createStartsOnTheStartDate() {
		RecurringTransactionCreateRequest request = createRequest(5L, null);
		RecurringTransaction rule = new RecurringTransaction();
		rule.setActive(false);
		Category category = category(5L);
		when(recurringTransactionMapper.toEntity(request)).thenReturn(rule);
		when(transactionService.openCategory(5L)).thenReturn(category);

		assertThat(service.create(request).nextDate()).isEqualTo(START);
		assertThat(rule.getAccount()).isSameAs(account);
		assertThat(rule.getCategory()).isSameAs(category);
		assertThat(rule.getAmount()).isEqualTo(new BigDecimal("500.0000"));
		assertThat(rule.isActive()).isTrue();
	}

	@Test
	void createWithBrokenRulesSavesNothing() {
		assertRule("recurringTransaction.endBeforeStart", Map.of(),
				() -> service.create(createRequest(null, START.minusDays(1))));
		account.setActive(false);
		assertRule("account.inactive", Map.of("accountId", 1L), () -> service.create(createRequest(null, null)));
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.empty());
		assertRule("account.unknown", Map.of("accountId", 1L), () -> service.create(createRequest(null, null)));

		verify(recurringTransactionRepository, never()).save(any());
	}

	@Test
	void updateOfOtherFieldsKeepsTheNextDateAndAClosedCategory() {
		RecurringTransaction rule = rule();
		rule.setNextDate(START.plusMonths(2));
		Category category = category(5L);
		category.setActive(false);
		rule.setCategory(category);
		stored(rule);
		RecurringTransactionUpdateRequest request = updateRequest(RecurrenceFrequency.MONTHLY, START, START.plusYears(1),
				5L);

		assertThat(service.update(3L, request).nextDate()).isEqualTo(START.plusMonths(2));
		assertThat(rule.getCategory()).isSameAs(category);
		assertThat(rule.getAmount()).isEqualTo(new BigDecimal("20.0000"));
		verify(recurringTransactionMapper).update(request, rule);
		verify(transactionService, never()).openCategory(any());
	}

	@Test
	void updateCanChangeOrRemoveTheCategory() {
		RecurringTransaction rule = rule();
		rule.setCategory(category(5L));
		stored(rule);
		Category other = category(6L);
		when(transactionService.openCategory(6L)).thenReturn(other);

		service.update(3L, updateRequest(RecurrenceFrequency.MONTHLY, START, null, 6L));
		assertThat(rule.getCategory()).isSameAs(other);

		service.update(3L, updateRequest(RecurrenceFrequency.MONTHLY, START, null, null));
		assertThat(rule.getCategory()).isNull();
	}

	@Test
	void updateOfTheStartDateRestartsTheRule() {
		RecurringTransaction rule = rule();
		rule.setNextDate(START.plusMonths(5));
		stored(rule);

		assertThat(service.update(3L, updateRequest(RecurrenceFrequency.WEEKLY, START.plusDays(3), null, null))
				.nextDate()).isEqualTo(START.plusDays(3));
	}

	@ParameterizedTest
	@CsvSource({ "WEEKLY, 2027-03-19", "YEARLY, 2028-01-15", "DAILY, 2027-03-15" })
	void updateOfTheFrequencyContinuesFromTheNextDate(RecurrenceFrequency frequency, LocalDate expected) {
		RecurringTransaction rule = rule();
		rule.setNextDate(LocalDate.of(2027, 3, 15));
		stored(rule);

		assertThat(service.update(3L, updateRequest(frequency, START, null, null)).nextDate()).isEqualTo(expected);
	}

	@Test
	void updateWithEndBeforeStartSavesNothing() {
		stored(rule());

		assertRule("recurringTransaction.endBeforeStart", Map.of(), () -> service.update(3L,
				updateRequest(RecurrenceFrequency.MONTHLY, START, START.minusDays(1), null)));
		verify(recurringTransactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void staleVersionThrowsConflictAndSavesNothing() {
		RecurringTransaction rule = rule();
		rule.setVersion(1);
		stored(rule);

		List<ThrowingCallable> calls = List.of(
				() -> service.update(3L, updateRequest(RecurrenceFrequency.MONTHLY, START, null, null)),
				() -> service.changeActive(3L, new RecurringTransactionActiveRequest(false, 0L)),
				() -> service.skip(3L, new RecurringTransactionSkipRequest(0L)),
				() -> service.saveNext(3L, KEY, new RecurringTransactionSaveRequest(null, null, 0L)));
		assertThat(calls).allSatisfy(call -> assertThatThrownBy(call)
				.isInstanceOf(ObjectOptimisticLockingFailureException.class));
		verify(recurringTransactionRepository, never()).saveAndFlush(any());
		verify(transactionService, never()).create(any(), any());
	}

	@Test
	void changeActiveClosesAndReopens() {
		RecurringTransaction rule = rule();
		stored(rule);

		assertThat(service.changeActive(3L, new RecurringTransactionActiveRequest(false, 0L)).active()).isFalse();
		assertThat(service.changeActive(3L, new RecurringTransactionActiveRequest(true, 0L)).active()).isTrue();
	}

	@Test
	void saveNextCreatesAProjectedTransactionAndMovesTheRule() {
		RecurringTransaction rule = rule();
		rule.setCategory(category(5L));
		stored(rule);
		TransactionResponse created = transactionResponse();
		when(transactionService.create(KEY, new TransactionCreateRequest(1L, START, "Rent", TransactionType.OUTFLOW,
				AMOUNT, BigDecimal.TWO, 5L, TransactionStatus.PROJECTED, null, null, null))).thenReturn(created);

		assertThat(service.saveNext(3L, KEY, new RecurringTransactionSaveRequest(null, BigDecimal.TWO, 0L)))
				.isSameAs(created);
		assertThat(rule.getNextDate()).isEqualTo(LocalDate.of(2027, 2, 15));
		verify(recurringTransactionRepository).saveAndFlush(rule);
	}

	@Test
	void saveNextCanUseAnotherAmountWithoutChangingTheRule() {
		RecurringTransaction rule = rule();
		stored(rule);
		when(transactionService.create(KEY, new TransactionCreateRequest(1L, START, "Rent", TransactionType.OUTFLOW,
				BigDecimal.TEN, null, null, TransactionStatus.PROJECTED, null, null, null)))
				.thenReturn(transactionResponse());

		service.saveNext(3L, KEY, new RecurringTransactionSaveRequest(BigDecimal.TEN, null, 0L));

		assertThat(rule.getAmount()).isEqualTo(AMOUNT);
	}

	@Test
	void saveNextRetryReturnsTheSameTransactionWithoutMovingTheRule() {
		RecurringTransaction rule = rule();
		// The first request already changed it.
		rule.setVersion(1);
		stored(rule);
		Transaction existing = new Transaction();
		TransactionResponse response = transactionResponse();
		when(transactionRepository.findByAccountIdAndIdempotencyKey(1L, KEY)).thenReturn(Optional.of(existing));
		when(transactionService.toResponse(existing)).thenReturn(response);

		assertThat(service.saveNext(3L, KEY, new RecurringTransactionSaveRequest(null, null, 0L))).isSameAs(response);
		assertThat(rule.getNextDate()).isEqualTo(START);
		verify(transactionService, never()).create(any(), any());
	}

	@Test
	void closedRuleCannotSaveOrSkip() {
		RecurringTransaction rule = rule();
		rule.setActive(false);
		stored(rule);

		assertCannotContinue("recurringTransaction.inactive");
	}

	@Test
	void theEndDateIsIncludedAndThenTheRuleIsFinished() {
		RecurringTransaction rule = rule();
		rule.setEndDate(START.plusMonths(1));
		stored(rule);

		assertThat(skip().nextDate()).isEqualTo(START.plusMonths(1));
		assertThat(skip().nextDate()).isNull();
		assertThat(service.get(3L).nextDate()).isNull();
		assertCannotContinue("recurringTransaction.finished");
		// Without the end date it continues where it stopped.
		rule.setEndDate(null);
		assertThat(service.get(3L).nextDate()).isEqualTo(START.plusMonths(2));
	}

	@ParameterizedTest
	@CsvSource({
			"DAILY, 2027-02-28, 2027-03-01, 2027-03-02",
			"WEEKLY, 2027-12-27, 2028-01-03, 2028-01-10",
			"MONTHLY, 2027-01-31, 2027-02-28, 2027-03-31",
			"YEARLY, 2028-02-29, 2029-02-28, 2030-02-28" })
	void datesAreCountedFromTheStartDate(RecurrenceFrequency frequency, LocalDate start, LocalDate second,
			LocalDate third) {
		RecurringTransaction rule = rule();
		rule.setFrequency(frequency);
		rule.setStartDate(start);
		rule.setNextDate(start);
		stored(rule);

		List<LocalDate> dates = new ArrayList<>();
		dates.add(skip().nextDate());
		dates.add(skip().nextDate());

		assertThat(dates).containsExactly(second, third);
		verify(transactionService, never()).create(any(), any());
	}

	private RecurringTransactionResponse skip() {
		return service.skip(3L, new RecurringTransactionSkipRequest(0L));
	}

	private void assertCannotContinue(String code) {
		assertRule(code, Map.of(), this::skip);
		assertRule(code, Map.of(),
				() -> service.saveNext(3L, KEY, new RecurringTransactionSaveRequest(null, null, 0L)));
		verify(transactionService, never()).create(any(), any());
	}

	private static void assertRule(String code, Map<String, Object> args, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo(code);
			assertThat(ex.getArgs()).isEqualTo(args);
		});
	}

	private void stored(RecurringTransaction rule) {
		when(recurringTransactionRepository.findByIdAndAccountUserId(3L, USER_ID)).thenReturn(Optional.of(rule));
	}

	private RecurringTransaction rule() {
		RecurringTransaction rule = new RecurringTransaction();
		rule.setId(3L);
		rule.setAccount(account);
		rule.setDescription("Rent");
		rule.setType(TransactionType.OUTFLOW);
		rule.setAmount(AMOUNT);
		rule.setFrequency(RecurrenceFrequency.MONTHLY);
		rule.setStartDate(START);
		rule.setNextDate(START);
		return rule;
	}

	private static RecurringTransactionCreateRequest createRequest(Long categoryId, LocalDate endDate) {
		return new RecurringTransactionCreateRequest(1L, "Rent", TransactionType.OUTFLOW, new BigDecimal("500"),
				categoryId, RecurrenceFrequency.MONTHLY, START, endDate);
	}

	private static RecurringTransactionUpdateRequest updateRequest(RecurrenceFrequency frequency, LocalDate startDate,
			LocalDate endDate, Long categoryId) {
		return new RecurringTransactionUpdateRequest("Rent", TransactionType.OUTFLOW, new BigDecimal("20"), categoryId,
				frequency, startDate, endDate, 0L);
	}

	private static TransactionResponse transactionResponse() {
		return new TransactionResponse(8L, START, null, "Rent", TransactionType.OUTFLOW, AMOUNT, BigDecimal.ONE, AMOUNT,
				null, TransactionStatus.PROJECTED, null, null, null, null, 0);
	}

	private static Account account() {
		Account account = new Account();
		account.setId(1L);
		return account;
	}

	private static Category category(Long id) {
		Category category = new Category();
		category.setId(id);
		return category;
	}
}
