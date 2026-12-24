package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionStatusRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.request.TransactionVersionRequest;
import com.shk.mybudget.dto.request.TransactionsStatusRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.TransactionMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.TransactionRepository;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID KEY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);
	private static final Sort BY_DATE_AND_ID = Sort.by(Sort.Direction.DESC, "date", "id");

	@Mock
	private TransactionRepository transactionRepository;
	@Mock
	private AccountRepository accountRepository;
	@Mock
	private CategoryRepository categoryRepository;
	@Mock
	private CategoryService categoryService;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private TransactionMapper transactionMapper;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private TransactionService service;

	@BeforeEach
	void setUp() {
		// Not every test reaches these.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 3));
		lenient().when(configurationService.baseCurrency()).thenReturn(currency("USD"));
		lenient().when(transactionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		lenient().when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		// The real mapper's numbers, so the tests see what the service sends.
		lenient().when(transactionMapper.toResponse(any(), any(), any(), any()))
				.thenAnswer(invocation -> response(invocation.getArgument(1), invocation.getArgument(2),
						invocation.getArgument(3)));
	}

	// --- list and get ---

	@Test
	void listWithoutFiltersRoundsTheNumbersAndAddsTheIdToTheOrder() {
		Transaction transaction = transaction(TransactionStatus.PENDING);
		when(transactionRepository.search(eq(USER_ID), isNull(), isNull(), eq(false), eq(false), isNull(),
				isNull(), isNull(), isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of(transaction)));

		Page<TransactionResponse> result = service.list(null, null, false, false, null, null, null, null, "  ",
				PageRequest.of(1, 20, Sort.by(Sort.Direction.DESC, "date")));

		assertThat(result.getContent()).containsExactly(
				response(new BigDecimal("10.13"), new BigDecimal("2.000"), new BigDecimal("20.25")));
		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(transactionRepository).search(any(), any(), any(), anyBoolean(), anyBoolean(), any(), any(), any(),
				any(), any(), pageable.capture());
		assertThat(pageable.getValue()).isEqualTo(PageRequest.of(1, 20, BY_DATE_AND_ID));
		verifyNoInteractions(categoryService);
	}

	@Test
	void listPassesEveryFilterWithTheCategoryBranch() {
		when(categoryService.branchIds(5L)).thenReturn(Set.of(5L, 6L));
		when(transactionRepository.search(USER_ID, 1L, Set.of(5L, 6L), true, true, TransactionType.OUTFLOW,
				TransactionStatus.PENDING, DATE, DATE.plusDays(1), "food", PageRequest.of(0, 20, BY_DATE_AND_ID)))
				.thenReturn(Page.empty());

		assertThat(service.list(1L, 5L, true, true, TransactionType.OUTFLOW, TransactionStatus.PENDING, DATE,
				DATE.plusDays(1), " food ", PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "date")))).isEmpty();
	}

	@Test
	void listIgnoresIncludeInitialWithoutAnAccount() {
		when(transactionRepository.search(eq(USER_ID), isNull(), isNull(), eq(false), eq(false), isNull(),
				isNull(), isNull(), isNull(), isNull(), any())).thenReturn(Page.empty());

		assertThat(service.list(null, null, false, true, null, null, null, null, null,
				PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "date")))).isEmpty();
	}

	@Test
	void getReturnsTheStoredNumbersAndARoundedBaseAmount() {
		givenStored(transaction(TransactionStatus.PENDING));

		assertThat(service.get(1L)).isEqualTo(
				response(new BigDecimal("10.1250"), new BigDecimal("2.000000"), new BigDecimal("20.25")));
	}

	@Test
	void getUnknownOrOtherUsersTransactionThrowsNotFound() {
		when(transactionRepository.findByIdAndAccountUserId(1L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(1L)).isInstanceOf(ResourceNotFoundException.class);
	}

	// --- create ---

	@Test
	void createSetsAccountCategoryKeyAndRateOneForTheBaseCurrency() {
		Account account = givenAccount("USD");
		Category category = category(5L, true);
		when(categoryRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(category));
		TransactionCreateRequest request = createRequest(TransactionStatus.PENDING, "9.5", 5L);
		Transaction mapped = givenMapped(request);

		TransactionResponse response = service.create(KEY, request);

		// The rate sent by the client is ignored.
		assertThat(response).isEqualTo(
				response(new BigDecimal("10.5000"), new BigDecimal("1.000000"), new BigDecimal("10.50")));
		assertThat(mapped.getAccount()).isSameAs(account);
		assertThat(mapped.getCategory()).isSameAs(category);
		assertThat(mapped.getIdempotencyKey()).isEqualTo(KEY);
		verify(transactionRepository).save(mapped);
	}

	@Test
	void createInAnotherCurrencyUsesTheSentRate() {
		givenAccount("CRC");
		TransactionCreateRequest request = createRequest(TransactionStatus.PENDING, "0.00195", null);
		givenMapped(request);

		assertThat(service.create(KEY, request)).isEqualTo(
				response(new BigDecimal("10.5000"), new BigDecimal("0.001950"), new BigDecimal("0.02")));
	}

	@Test
	void createInAnotherCurrencyWithoutRateIsRejected() {
		givenAccount("CRC");
		TransactionCreateRequest request = createRequest(TransactionStatus.PENDING, null, null);
		givenMapped(request);

		assertRejected("transaction.exchangeRateRequired", () -> service.create(KEY, request));
	}

	@Test
	void createWithAUsedKeyReturnsTheFirstTransactionEvenIfTheAccountIsNowClosed() {
		givenAccount("USD").setActive(false);
		when(transactionRepository.findByAccountIdAndIdempotencyKey(1L, KEY))
				.thenReturn(Optional.of(transaction(TransactionStatus.PENDING)));

		assertThat(service.create(KEY, createRequest(TransactionStatus.PENDING, null, null)).amount())
				.isEqualTo(new BigDecimal("10.1250"));
		verify(transactionRepository, never()).save(any());
	}

	@Test
	void createInUnknownOrOtherUsersAccountIsRejected() {
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.empty());

		assertRejected("account.unknown",
				() -> service.create(KEY, createRequest(TransactionStatus.PENDING, null, null)));
	}

	@Test
	void createInAClosedAccountIsRejected() {
		givenAccount("USD").setActive(false);

		assertRejected("account.inactive",
				() -> service.create(KEY, createRequest(TransactionStatus.PENDING, null, null)));
	}

	@Test
	void createASecondInitialBalanceIsRejected() {
		givenAccount("USD");
		when(transactionRepository.existsByAccountIdAndStatus(1L, TransactionStatus.INITIAL)).thenReturn(true);

		assertRejected("transaction.initialExists",
				() -> service.create(KEY, createRequest(TransactionStatus.INITIAL, null, null)));
	}

	@Test
	void createAnInitialBalanceWithCategoryIsRejected() {
		givenAccount("USD");
		TransactionCreateRequest request = createRequest(TransactionStatus.INITIAL, null, 5L);
		givenMapped(request);

		assertRejected("transaction.initialCategory", () -> service.create(KEY, request));
	}

	@Test
	void createWithUnknownOrClosedCategoryIsRejected() {
		givenAccount("USD");
		TransactionCreateRequest request = createRequest(TransactionStatus.PENDING, null, 5L);
		givenMapped(request);
		when(categoryRepository.findByIdAndUserId(5L, USER_ID))
				.thenReturn(Optional.empty(), Optional.of(category(5L, false)));

		assertRejected("category.unknown", () -> service.create(KEY, request));
		assertRejected("category.inactive", () -> service.create(KEY, request));
	}

	// --- update ---

	@Test
	void updateCopiesTheFieldsAndKeepsAClosedCategoryThatDoesNotChange() {
		Transaction transaction = givenStored(transaction(TransactionStatus.PENDING));
		Category closed = category(5L, false);
		transaction.setCategory(closed);
		TransactionUpdateRequest request = updateRequest(5L, 3L);

		service.update(1L, request);

		verify(transactionMapper).update(request, transaction);
		assertThat(transaction.getCategory()).isSameAs(closed);
		assertThat(transaction.getExchangeRate()).isEqualTo(new BigDecimal("1.000000"));
		verify(transactionRepository).saveAndFlush(transaction);
	}

	@Test
	void updateWithoutCategoryRemovesIt() {
		Transaction transaction = givenStored(transaction(TransactionStatus.PENDING));
		transaction.setCategory(category(5L, true));

		service.update(1L, updateRequest(null, 3L));

		assertThat(transaction.getCategory()).isNull();
	}

	@Test
	void updateWithStaleVersionThrowsConflict() {
		givenStored(transaction(TransactionStatus.PENDING));

		assertThatThrownBy(() -> service.update(1L, updateRequest(null, 2L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(transactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void aReconciledTransactionCannotBeEditedOrDeleted() {
		givenStored(transaction(TransactionStatus.RECONCILED));

		assertRejected("transaction.reconciled", () -> service.update(1L, updateRequest(null, 3L)));
		assertRejected("transaction.reconciled", () -> service.delete(1L));
	}

	@Test
	void aClosedAccountIsReadOnly() {
		givenStored(transaction(TransactionStatus.PENDING)).getAccount().setActive(false);

		assertRejected("account.inactive", () -> service.update(1L, updateRequest(null, 3L)));
		assertRejected("account.inactive",
				() -> service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.RECONCILED, 3L)));
		assertRejected("account.inactive", () -> service.delete(1L));
	}

	@Test
	void aTransferTransactionIsNotEditedOrDeletedOnItsOwnButChangesStatus() {
		Transaction transaction = givenStored(transaction(TransactionStatus.PENDING));
		transaction.setTransferTransactionId(2L);

		assertRejected("transaction.partOfTransfer", () -> service.update(1L, updateRequest(null, 3L)));
		assertRejected("transaction.partOfTransfer", () -> service.delete(1L));

		service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.RECONCILED, 3L));
		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.RECONCILED);
	}

	// --- status ---

	@Test
	void changeStatusAlsoTakesAReconciledTransactionBack() {
		Transaction transaction = givenStored(transaction(TransactionStatus.RECONCILED));

		service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.PENDING, 3L));

		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PENDING);
		verify(transactionRepository).saveAndFlush(transaction);
	}

	@Test
	void changeStatusToOrFromInitialIsRejected() {
		when(transactionRepository.findByIdAndAccountUserId(1L, USER_ID)).thenReturn(
				Optional.of(transaction(TransactionStatus.PENDING)), Optional.of(transaction(TransactionStatus.INITIAL)));

		assertRejected("transaction.initialStatusFixed",
				() -> service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.INITIAL, 3L)));
		assertRejected("transaction.initialStatusFixed",
				() -> service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.PENDING, 3L)));
	}

	@Test
	void changeStatusWithStaleVersionThrowsConflict() {
		Transaction transaction = givenStored(transaction(TransactionStatus.PENDING));

		assertThatThrownBy(
				() -> service.changeStatus(1L, new TransactionStatusRequest(TransactionStatus.RECONCILED, 2L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PENDING);
	}

	// --- change several statuses ---

	@Test
	void changeStatusesChangesAllAndReturnsThemInTheRequestOrder() {
		Transaction first = transaction(1L, TransactionStatus.PENDING);
		Transaction second = transaction(2L, TransactionStatus.PROJECTED);
		second.setAmount(new BigDecimal("5.0000"));
		givenAllStored(first, second);

		List<TransactionResponse> responses = service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(2L, 3L), version(1L, 3L)));

		assertThat(responses).extracting(TransactionResponse::amount)
				.containsExactly(new BigDecimal("5.0000"), new BigDecimal("10.1250"));
		assertThat(first.getStatus()).isEqualTo(TransactionStatus.RECONCILED);
		assertThat(second.getStatus()).isEqualTo(TransactionStatus.RECONCILED);
		verify(transactionRepository).saveAllAndFlush(List.of(second, first));
	}

	@Test
	void changeStatusesLeavesTheOnesAlreadyInTheStatusEvenWithAnOldVersionOrAClosedAccount() {
		Transaction done = transaction(1L, TransactionStatus.RECONCILED);
		done.getAccount().setActive(false);
		givenAllStored(done);

		assertThat(service.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 2L)))).hasSize(1);
		verify(transactionRepository).saveAllAndFlush(List.of());
	}

	@Test
	void changeStatusesWithAStaleVersionChangesNone() {
		Transaction first = transaction(1L, TransactionStatus.PENDING);
		givenAllStored(first, transaction(2L, TransactionStatus.PENDING));

		assertThatThrownBy(() -> service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 3L), version(2L, 2L))))
				.isInstanceOfSatisfying(ObjectOptimisticLockingFailureException.class,
						ex -> assertThat(ex.getIdentifier()).isEqualTo(2L));
		assertNoneChanged(first);
	}

	@Test
	void changeStatusesWithAnUnknownOrOtherUsersTransactionChangesNone() {
		Transaction first = transaction(1L, TransactionStatus.PENDING);
		givenAllStored(first);

		assertThatThrownBy(() -> service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 3L), version(2L, 0L))))
				.isInstanceOfSatisfying(ResourceNotFoundException.class,
						ex -> assertThat(ex.getArgs()).containsEntry("id", 2L));
		assertNoneChanged(first);
	}

	@Test
	void changeStatusesInAClosedAccountChangesNone() {
		Transaction first = transaction(1L, TransactionStatus.PENDING);
		Transaction closed = transaction(2L, TransactionStatus.PENDING);
		closed.getAccount().setActive(false);
		givenAllStored(first, closed);

		assertRejected("account.inactive", () -> service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 3L), version(2L, 3L))));
		assertNoneChanged(first);
	}

	@Test
	void changeStatusesToOrFromInitialChangesNone() {
		Transaction first = transaction(1L, TransactionStatus.PENDING);
		givenAllStored(first, transaction(2L, TransactionStatus.INITIAL));

		assertRejected("transaction.initialStatusFixed", () -> service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 3L), version(2L, 3L))));
		assertRejected("transaction.initialStatusFixed", () -> service
				.changeStatuses(statusesRequest(TransactionStatus.INITIAL, version(1L, 3L), version(2L, 3L))));
		assertNoneChanged(first);
	}

	@Test
	void changeStatusesWithARepeatedTransactionIsRejected() {
		assertRejected("transaction.repeated", () -> service
				.changeStatuses(statusesRequest(TransactionStatus.RECONCILED, version(1L, 3L), version(1L, 2L))));
		verifyNoInteractions(transactionRepository);
	}

	// --- delete ---

	@Test
	void deleteRemovesTheTransaction() {
		Transaction transaction = givenStored(transaction(TransactionStatus.PENDING));

		service.delete(1L);

		verify(transactionRepository).delete(transaction);
	}

	private void assertRejected(String code, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessRuleException.class,
				ex -> assertThat(ex.getCode()).isEqualTo(code));
		verify(transactionRepository, never()).save(any());
		verify(transactionRepository, never()).saveAndFlush(any());
		verify(transactionRepository, never()).delete(any(Transaction.class));
	}

	private Account givenAccount(String currencyCode) {
		Account account = account(currencyCode);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		return account;
	}

	private Transaction givenStored(Transaction transaction) {
		when(transactionRepository.findByIdAndAccountUserId(1L, USER_ID)).thenReturn(Optional.of(transaction));
		return transaction;
	}

	private void givenAllStored(Transaction... transactions) {
		when(transactionRepository.findByIdInAndAccountUserId(any(), eq(USER_ID))).thenReturn(List.of(transactions));
	}

	private void assertNoneChanged(Transaction pending) {
		assertThat(pending.getStatus()).isEqualTo(TransactionStatus.PENDING);
		verify(transactionRepository, never()).saveAllAndFlush(any());
	}

	private static TransactionsStatusRequest statusesRequest(TransactionStatus status,
			TransactionVersionRequest... transactions) {
		return new TransactionsStatusRequest(status, List.of(transactions));
	}

	private static TransactionVersionRequest version(Long id, Long version) {
		return new TransactionVersionRequest(id, version);
	}

	private Transaction givenMapped(TransactionCreateRequest request) {
		Transaction mapped = new Transaction();
		mapped.setAmount(request.amount());
		mapped.setStatus(request.status());
		when(transactionMapper.toEntity(request)).thenReturn(mapped);
		return mapped;
	}

	private static TransactionCreateRequest createRequest(TransactionStatus status, String rate, Long categoryId) {
		return new TransactionCreateRequest(1L, DATE, "Lunch", TransactionType.OUTFLOW, new BigDecimal("10.5"),
				rate == null ? null : new BigDecimal(rate), categoryId, status, null, null, null);
	}

	private static TransactionUpdateRequest updateRequest(Long categoryId, Long version) {
		return new TransactionUpdateRequest(DATE, "Lunch", TransactionType.OUTFLOW, new BigDecimal("10.5"), null,
				categoryId, null, null, null, version);
	}

	/** Version 3, amount 10.125 at rate 2, in an open USD account. */
	private static Transaction transaction(TransactionStatus status) {
		Transaction transaction = new Transaction();
		transaction.setId(1L);
		transaction.setVersion(3);
		transaction.setAccount(account("USD"));
		transaction.setStatus(status);
		transaction.setAmount(new BigDecimal("10.1250"));
		transaction.setExchangeRate(new BigDecimal("2.000000"));
		return transaction;
	}

	private static Transaction transaction(Long id, TransactionStatus status) {
		Transaction transaction = transaction(status);
		transaction.setId(id);
		return transaction;
	}

	private static Account account(String currencyCode) {
		Account account = new Account();
		account.setId(1L);
		account.setCurrency(currency(currencyCode));
		return account;
	}

	private static Currency currency(String code) {
		Currency currency = new Currency();
		currency.setCode(code);
		return currency;
	}

	private static Category category(Long id, boolean active) {
		Category category = new Category();
		category.setId(id);
		category.setActive(active);
		return category;
	}

	private static TransactionResponse response(BigDecimal amount, BigDecimal exchangeRate, BigDecimal baseAmount) {
		return new TransactionResponse(1L, DATE, null, "Lunch", TransactionType.OUTFLOW, amount, exchangeRate,
				baseAmount, null, TransactionStatus.PENDING, null, null, null, null, 0);
	}
}
