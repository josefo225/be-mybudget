package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.TransferCreateRequest;
import com.shk.mybudget.dto.request.TransferUpdateRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.dto.response.TransferResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.TransactionRepository;

/** The base currency is USD; account 1 is the source and account 2 the destination. */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID KEY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);

	@Mock
	private TransactionRepository transactionRepository;
	@Mock
	private AccountRepository accountRepository;
	@Mock
	private TransactionService transactionService;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private TransferService service;

	private Transaction from;
	private Transaction to;

	@BeforeEach
	void setUp() {
		// Not every test reaches these.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.baseCurrency()).thenReturn(currency("USD"));
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 3));
		lenient().when(transactionService.toResponse(any())).thenAnswer(invocation -> response(invocation.getArgument(0)));
		// The database gives the ids: 10 to the first one saved, 11 to the second.
		lenient().when(transactionRepository.save(any())).thenAnswer(invocation -> {
			Transaction transaction = invocation.getArgument(0);
			transaction.setId(transaction.getType() == TransactionType.OUTFLOW ? 10L : 11L);
			return transaction;
		});
	}

	// --- get ---

	@Test
	void getReturnsBothSidesInOrderFromEitherId() {
		givenStored("USD", "CRC");

		TransferResponse expected = new TransferResponse(response(from), response(to), new BigDecimal("512.300"));
		assertThat(service.get(10L)).isEqualTo(expected);
		assertThat(service.get(11L)).isEqualTo(expected);
	}

	@Test
	void getOfAnUnknownOrNormalTransactionThrowsNotFound() {
		givenStored("USD", "CRC");
		from.setTransferTransactionId(null);
		when(transactionRepository.findByIdAndAccountUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> service.get(10L)).isInstanceOfSatisfying(ResourceNotFoundException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("transfer.notFound"));
	}

	// --- create ---

	@Test
	void createSavesTwoLinkedTransactions() {
		givenAccounts("USD", "CRC");

		TransferResponse response = service.create(KEY, createRequest("100", "51230", null, null));

		captureSaved();
		assertThat(from.getType()).isEqualTo(TransactionType.OUTFLOW);
		assertThat(from.getAccount().getId()).isEqualTo(1L);
		assertThat(from.getIdempotencyKey()).isEqualTo(KEY);
		assertThat(from.getTransferTransactionId()).isEqualTo(11L);
		assertThat(from.getAmount()).isEqualTo(new BigDecimal("100.0000"));
		assertThat(to.getType()).isEqualTo(TransactionType.INFLOW);
		assertThat(to.getAccount().getId()).isEqualTo(2L);
		assertThat(to.getIdempotencyKey()).isNull();
		assertThat(to.getTransferTransactionId()).isEqualTo(10L);
		assertThat(to.getAmount()).isEqualTo(new BigDecimal("51230.0000"));
		for (Transaction transaction : new Transaction[] { from, to }) {
			assertThat(transaction.getDate()).isEqualTo(DATE);
			assertThat(transaction.getDescription()).isEqualTo("Savings");
			assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PENDING);
			assertThat(transaction.getCategory()).isNull();
		}
		assertThat(response.rate()).isEqualTo(new BigDecimal("512.300"));
	}

	@Test
	void theRatesToTheBaseCurrencyComeFromTheAmounts() {
		// baseRate is ignored when one of the accounts is in the base currency.
		assertBaseRates("USD", "CRC", createRequest("100", "51230", null, "9"), "1.000000", "0.001952");
		assertBaseRates("CRC", "USD", createRequest("51230", "100", null, "9"), "0.001952", "1.000000");
		assertBaseRates("USD", "USD", createRequest("100", "100.00", null, null), "1.000000", "1.000000");
		// 51230 CRC * 0.002 = 102.46 USD = 2000 MXN * 0.05123
		assertBaseRates("CRC", "MXN", createRequest("51230", "2000", null, "0.002"), "0.002000", "0.051230");
		assertBaseRates("CRC", "CRC", createRequest("500", "500", null, "0.002"), "0.002000", "0.002000");
	}

	@Test
	void withoutAnAccountInTheBaseCurrencyTheBaseRateIsRequired() {
		givenAccounts("CRC", "MXN");

		assertRejected("transfer.baseRateRequired",
				() -> service.create(KEY, createRequest("51230", "2000", null, null)));
	}

	@Test
	void aSentRateMustMatchTheAmountsWithinOneUnitOfTheDestination() {
		givenAccounts("USD", "CRC");

		// 100 * 512.30 = 51230
		assertRejected("transfer.rateMismatch",
				() -> service.create(KEY, createRequest("100", "51231.0001", "512.30", null)));
		assertRejected("transfer.rateMismatch",
				() -> service.create(KEY, createRequest("100", "51228.9999", "512.30", null)));
		service.create(KEY, createRequest("100", "51231", "512.30", null));
		service.create(KEY, createRequest("100", "51229", "512.30", null));
	}

	@Test
	void inTheSameCurrencyTheAmountsMustBeEqual() {
		givenAccounts("USD", "USD");

		assertRejected("transfer.amountsDiffer", () -> service.create(KEY, createRequest("100", "99.99", null, null)));
	}

	@Test
	void amountsTooFarApartForAnExchangeRateAreRejected() {
		givenAccounts("USD", "CRC");

		assertRejected("transfer.rateOutOfRange",
				() -> service.create(KEY, createRequest("0.0001", "999999999", null, null)));
		assertRejected("transfer.rateOutOfRange",
				() -> service.create(KEY, createRequest("999999999999999", "0.0001", null, null)));
	}

	@Test
	void createWithAUsedKeyReturnsTheFirstTransferEvenIfAnAccountIsNowClosed() {
		givenStored("USD", "CRC");
		from.getAccount().setActive(false);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(from.getAccount()));
		when(accountRepository.findByIdAndUserId(2L, USER_ID)).thenReturn(Optional.of(to.getAccount()));
		when(transactionRepository.findByAccountIdAndIdempotencyKey(1L, KEY)).thenReturn(Optional.of(from));

		assertThat(service.create(KEY, createRequest("1", "2", null, null)).to().amount())
				.isEqualTo(new BigDecimal("51230.0000"));
		verify(transactionRepository, never()).save(any());
	}

	@Test
	void createRejectsTheSameAccountUnknownAccountsAndInitialStatus() {
		assertRejected("transfer.sameAccount", () -> service.create(KEY, new TransferCreateRequest(1L, 1L, DATE,
				"Savings", BigDecimal.ONE, BigDecimal.ONE, null, null, TransactionStatus.PENDING)));

		givenAccounts("USD", "USD");
		assertRejected("transfer.initialStatus", () -> service.create(KEY, new TransferCreateRequest(1L, 2L, DATE,
				"Savings", BigDecimal.ONE, BigDecimal.ONE, null, null, TransactionStatus.INITIAL)));

		when(accountRepository.findByIdAndUserId(2L, USER_ID)).thenReturn(Optional.empty());
		assertRejected("account.unknown", () -> service.create(KEY, createRequest("1", "1", null, null)));
	}

	@Test
	void createRejectsAClosedAccountOnEitherSide() {
		Account[] accounts = givenAccounts("USD", "USD");

		accounts[1].setActive(false);
		assertRejected("account.inactive", () -> service.create(KEY, createRequest("1", "1", null, null)));
		accounts[1].setActive(true);
		accounts[0].setActive(false);
		assertRejected("account.inactive", () -> service.create(KEY, createRequest("1", "1", null, null)));
	}

	// --- update ---

	@Test
	void updateChangesBothAmountsAndTheirRates() {
		givenStored("USD", "CRC");

		TransferResponse response = service.update(11L, updateRequest("200", "100000", "500", 3L, 4L));

		assertThat(from.getAmount()).isEqualTo(new BigDecimal("200.0000"));
		assertThat(to.getAmount()).isEqualTo(new BigDecimal("100000.0000"));
		assertThat(to.getExchangeRate()).isEqualTo(new BigDecimal("0.002000"));
		assertThat(response.rate()).isEqualTo(new BigDecimal("500.000"));
		verify(transactionRepository).saveAndFlush(from);
		verify(transactionRepository).saveAndFlush(to);
	}

	@Test
	void updateChecksTheRateLikeCreate() {
		givenStored("USD", "CRC");

		assertRejected("transfer.rateMismatch",
				() -> service.update(10L, updateRequest("200", "100000", "512.30", 3L, 4L)));
	}

	@Test
	void updateWithAStaleVersionOnEitherSideThrowsConflict() {
		givenStored("USD", "CRC");

		assertThatThrownBy(() -> service.update(10L, updateRequest("200", "100000", null, 2L, 4L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		assertThatThrownBy(() -> service.update(10L, updateRequest("200", "100000", null, 3L, 3L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(transactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void aReconciledSideOrAClosedAccountBlocksUpdateAndDelete() {
		givenStored("USD", "CRC");

		to.setStatus(TransactionStatus.RECONCILED);
		assertRejected("transaction.reconciled", () -> service.update(10L, updateRequest("1", "500", null, 3L, 4L)));
		assertRejected("transaction.reconciled", () -> service.delete(10L));
		to.getAccount().setActive(false);
		assertRejected("account.inactive", () -> service.update(10L, updateRequest("1", "500", null, 3L, 4L)));
		assertRejected("account.inactive", () -> service.delete(10L));
	}

	// --- delete ---

	@Test
	void deleteUnlinksAndRemovesBoth() {
		givenStored("USD", "CRC");

		service.delete(11L);

		assertThat(from.getTransferTransactionId()).isNull();
		InOrder order = inOrder(transactionRepository);
		order.verify(transactionRepository).saveAndFlush(from);
		order.verify(transactionRepository).delete(to);
		order.verify(transactionRepository).delete(from);
	}

	private void assertBaseRates(String fromCurrency, String toCurrency, TransferCreateRequest request, String fromRate,
			String toRate) {
		givenAccounts(fromCurrency, toCurrency);
		service.create(KEY, request);
		captureSaved();
		assertThat(from.getExchangeRate()).isEqualTo(new BigDecimal(fromRate));
		assertThat(to.getExchangeRate()).isEqualTo(new BigDecimal(toRate));
	}

	private void assertRejected(String code, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessRuleException.class,
				ex -> assertThat(ex.getCode()).isEqualTo(code));
		verify(transactionRepository, never()).save(any());
		verify(transactionRepository, never()).saveAndFlush(any());
		verify(transactionRepository, never()).delete(any(Transaction.class));
	}

	/** The last two transactions saved. */
	private void captureSaved() {
		ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
		verify(transactionRepository, atLeast(2)).save(saved.capture());
		int size = saved.getAllValues().size();
		from = saved.getAllValues().get(size - 2);
		to = saved.getAllValues().get(size - 1);
	}

	private Account[] givenAccounts(String fromCurrency, String toCurrency) {
		Account[] accounts = { account(1L, fromCurrency), account(2L, toCurrency) };
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(accounts[0]));
		when(accountRepository.findByIdAndUserId(2L, USER_ID)).thenReturn(Optional.of(accounts[1]));
		return accounts;
	}

	/** A pending transfer of 100 (id 10, version 3) to 51230 (id 11, version 4). */
	private void givenStored(String fromCurrency, String toCurrency) {
		from = stored(10L, 3, TransactionType.OUTFLOW, "100.0000", account(1L, fromCurrency), 11L);
		to = stored(11L, 4, TransactionType.INFLOW, "51230.0000", account(2L, toCurrency), 10L);
		lenient().when(transactionRepository.findByIdAndAccountUserId(10L, USER_ID)).thenReturn(Optional.of(from));
		lenient().when(transactionRepository.findByIdAndAccountUserId(11L, USER_ID)).thenReturn(Optional.of(to));
	}

	private static Transaction stored(Long id, long version, TransactionType type, String amount, Account account,
			Long otherId) {
		Transaction transaction = new Transaction();
		transaction.setId(id);
		transaction.setVersion(version);
		transaction.setType(type);
		transaction.setAmount(new BigDecimal(amount));
		transaction.setAccount(account);
		transaction.setStatus(TransactionStatus.PENDING);
		transaction.setTransferTransactionId(otherId);
		return transaction;
	}

	private static TransferCreateRequest createRequest(String fromAmount, String toAmount, String rate,
			String baseRate) {
		return new TransferCreateRequest(1L, 2L, DATE, "Savings", new BigDecimal(fromAmount), new BigDecimal(toAmount),
				rate == null ? null : new BigDecimal(rate), baseRate == null ? null : new BigDecimal(baseRate),
				TransactionStatus.PENDING);
	}

	private static TransferUpdateRequest updateRequest(String fromAmount, String toAmount, String rate,
			Long fromVersion, Long toVersion) {
		return new TransferUpdateRequest(new BigDecimal(fromAmount), new BigDecimal(toAmount),
				rate == null ? null : new BigDecimal(rate), null, fromVersion, toVersion);
	}

	private static Account account(Long id, String currencyCode) {
		Account account = new Account();
		account.setId(id);
		account.setCurrency(currency(currencyCode));
		return account;
	}

	private static Currency currency(String code) {
		Currency currency = new Currency();
		currency.setCode(code);
		return currency;
	}

	private static TransactionResponse response(Transaction transaction) {
		return new TransactionResponse(transaction.getId(), null, null, null, transaction.getType(),
				transaction.getAmount(), null, null, null, null, null, null, null, null, 0);
	}
}
