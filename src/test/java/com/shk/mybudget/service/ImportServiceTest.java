package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.ImportFormat;
import com.shk.mybudget.dto.request.ImportRequest;
import com.shk.mybudget.dto.request.ImportRowRequest;
import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.ImportMatchResponse;
import com.shk.mybudget.dto.response.ImportResponse;
import com.shk.mybudget.dto.response.ImportRowResponse;
import com.shk.mybudget.dto.response.ImportRowStatus;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.ImportMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.TransactionRepository;

@ExtendWith(MockitoExtension.class)
class ImportServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final byte[] FILE = { 1 };
	private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

	@Mock
	private AccountRepository accountRepository;
	@Mock
	private TransactionRepository transactionRepository;
	@Mock
	private CategoryRepository categoryRepository;
	@Mock
	private TransactionService transactionService;
	@Mock
	private BacStatementReader bacStatementReader;
	@Mock
	private CustomStatementReader customStatementReader;
	@Mock
	private ImportMapper importMapper;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private ImportService service;

	private final Account account = account();

	@BeforeEach
	void setUp() {
		// Not every test reaches these. The mapper only gathers what the service gives it.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		lenient().when(accountRepository.findAndLock(1L, USER_ID)).thenReturn(Optional.of(account));
		lenient().when(importMapper.toMatch(any())).thenAnswer(call -> new ImportMatchResponse(
				call.<Transaction>getArgument(0).getId(), null, null, null, null, null));
		lenient().when(importMapper.toRow(any(), any(), any(), any(), any())).thenAnswer(call -> {
			StatementRow row = call.getArgument(0);
			Category category = call.getArgument(1);
			return new ImportRowResponse(call.getArgument(2), row.date(), row.description(), row.type(), row.amount(),
					row.exchangeRate(), category == null ? null : new CategorySummaryResponse(category.getId(), null),
					row.bankReference(), row.bankDescription(), call.getArgument(3), call.getArgument(4));
		});
	}

	@Test
	void previewSuggestsCreatingARowWithoutMatches() {
		stored(transaction(1L, DAY, "99"), transaction(2L, DAY.minusDays(6), "10"),
				bank(transaction(3L, DAY, "10"), DAY, "OTHER", "SHOP"));

		assertThat(preview(row("REF", "SHOP", "10"))).singleElement().satisfies(row -> {
			assertThat(row.status()).isEqualTo(ImportRowStatus.NEW);
			assertThat(row.transactionId()).isNull();
			assertThat(row.matches()).isEmpty();
		});
		// Up to 30 days before and after the file.
		verify(transactionRepository).findToImport(1L, DAY.minusDays(30), DAY.plusDays(30));
	}

	@Test
	void previewNeverMatchesTheOppositeDirection() {
		Transaction inflow = transaction(1L, DAY, "10");
		inflow.setType(TransactionType.INFLOW);
		stored(inflow);

		assertThat(preview(row("REF", "SHOP", "10")).getFirst().status()).isEqualTo(ImportRowStatus.NEW);
	}

	@Test
	void theInitialBalanceIsNeverAMatch() {
		Transaction initial = transaction(1L, DAY, "10");
		initial.setStatus(TransactionStatus.INITIAL);
		stored(initial);

		assertThat(preview(row("REF", "SHOP", "10")).getFirst().matches()).isEmpty();
		assertRule("import.matchInvalid", Map.of("transactionId", 1L),
				() -> service.create(1L, new ImportRequest(null, List.of(request("10", 1L)))));
	}

	@Test
	void previewPrefersTheSameBankDataThenTheNearestDate() {
		stored(transaction(1L, DAY.minusDays(1), "10.0000"), transaction(2L, DAY, "10"),
				bank(transaction(3L, DAY.minusDays(20), "10"), null, " ref ", null),
				bank(transaction(4L, DAY.minusDays(15), "10"), null, null, "shop   san jose"));

		ImportRowResponse row = preview(row("REF", "SHOP SAN JOSE", "10")).getFirst();

		assertThat(row.status()).isEqualTo(ImportRowStatus.MATCHED);
		assertThat(row.transactionId()).isEqualTo(4L);
		assertThat(row.matches()).extracting(ImportMatchResponse::id).containsExactly(4L, 3L, 2L, 1L);
	}

	@Test
	void previewSuggestsEachTransactionForOneRowOnly() {
		stored(transaction(1L, DAY, "10"));

		List<ImportRowResponse> rows = preview(
				new StatementRow(1, DAY.minusDays(2), "A", TransactionType.OUTFLOW, new BigDecimal("10"), null, null,
						null, "A"),
				row(null, "B", "10"));

		assertThat(rows).extracting(ImportRowResponse::transactionId).containsExactly(null, 1L);
		assertThat(rows).extracting(ImportRowResponse::status)
				.containsExactly(ImportRowStatus.NEW, ImportRowStatus.MATCHED);
		// The user can still choose it for the other row.
		assertThat(rows.getFirst().matches()).hasSize(1);
	}

	@Test
	void previewCountsTwinRowsAlreadyImported() {
		stored(reconciled(bank(transaction(1L, DAY, "10"), DAY, "REF", "SHOP")));

		assertThat(preview(row("REF", "SHOP", "10"), row("REF", "SHOP", "10"))).extracting(ImportRowResponse::status)
				.containsExactly(ImportRowStatus.IMPORTED, ImportRowStatus.NEW);
	}

	@Test
	void previewMatchesAPendingTransactionWithTheSameBankData() {
		stored(bank(transaction(1L, DAY, "10"), DAY, "REF", "SHOP"));

		assertThat(preview(row("REF", "SHOP", "10")).getFirst().status()).isEqualTo(ImportRowStatus.MATCHED);
	}

	/** The same shop and price every month, without references: each month is another movement. */
	@Test
	void previewDoesNotMatchAnotherMonthOfTheSameMovement() {
		stored(reconciled(bank(transaction(1L, DAY.minusDays(30), "10"), DAY.minusDays(30), null, "NETFLIX")));

		assertThat(preview(row(null, "NETFLIX", "10")).getFirst().status()).isEqualTo(ImportRowStatus.NEW);
	}

	@Test
	void previewFindsCategoriesByTheirPath() {
		Category food = category(1L, "Food", null);
		Category out = category(2L, "Out", food);
		Category closed = category(3L, "Old", null);
		closed.setActive(false);
		when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(food, out, closed));
		stored();

		assertThat(preview(custom("food>OUT"), custom("Food"), custom(null)))
				.extracting(row -> row.category() == null ? null : row.category().id()).containsExactly(2L, 1L, null);
		for (String path : List.of("Out", "Old")) {
			assertRule("import.invalidRow", Map.of("line", 7, "column", "category"), () -> preview(custom(path)));
		}
	}

	@Test
	void previewReadsEachFormatWithItsReader() {
		stored();
		when(customStatementReader.read(FILE)).thenReturn(new Statement(null, List.of(row(null, "A", "1"))));

		assertThat(service.preview(1L, ImportFormat.CUSTOM, FILE).rows()).hasSize(1);
		verify(bacStatementReader, never()).read(any());
	}

	@Test
	void previewRejectsEmptyFilesAndOtherCurrencies() {
		when(bacStatementReader.read(FILE)).thenReturn(new Statement("CRC", List.of()),
				new Statement("USD", List.of(row(null, "A", "1"))));

		assertRule("import.empty", Map.of(), () -> service.preview(1L, ImportFormat.BAC, FILE));
		assertRule("import.currencyMismatch", Map.of("fileCurrency", "USD", "accountCurrency", "CRC"),
				() -> service.preview(1L, ImportFormat.BAC, FILE));
	}

	@Test
	void unknownOrClosedAccountsAreRejected() {
		ImportRequest request = new ImportRequest(null, List.of(request("10", null)));
		account.setActive(false);
		assertRule("account.inactive", Map.of("accountId", 1L), () -> service.preview(1L, ImportFormat.BAC, FILE));
		assertRule("account.inactive", Map.of("accountId", 1L), () -> service.create(1L, request));

		assertThatThrownBy(() -> service.preview(9L, ImportFormat.BAC, FILE))
				.isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> service.create(9L, request)).isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void createSavesNewRowsAsReconciledWithTheirRateOrTheGeneralOne() {
		stored();
		ImportRowRequest own = new ImportRowRequest(DAY, "Lunch", TransactionType.OUTFLOW, BigDecimal.TEN,
				BigDecimal.TWO, 5L, "REF", "SHOP", null);

		ImportResponse response = service.create(1L, new ImportRequest(BigDecimal.ONE, List.of(own, request("20", null))));

		assertThat(response).isEqualTo(new ImportResponse(2, 0, 0));
		verify(transactionService).create(any(), eq(new TransactionCreateRequest(1L, DAY, "Lunch",
				TransactionType.OUTFLOW, BigDecimal.TEN, BigDecimal.TWO, 5L, TransactionStatus.RECONCILED, DAY, "REF",
				"SHOP")));
		verify(transactionService).create(any(), eq(new TransactionCreateRequest(1L, DAY, "Text",
				TransactionType.OUTFLOW, new BigDecimal("20"), BigDecimal.ONE, null, TransactionStatus.RECONCILED, DAY,
				"REF", "SHOP")));
	}

	@Test
	void createReconcilesMatchesKeepingWhatTheUserWrote() {
		Transaction transaction = transaction(1L, DAY.minusDays(3), "10.0000");
		transaction.setDescription("Mine");
		stored(transaction);

		assertThat(service.create(1L, new ImportRequest(null, List.of(request("10", 1L)))))
				.isEqualTo(new ImportResponse(0, 1, 0));
		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.RECONCILED);
		assertThat(transaction.getBankDate()).isEqualTo(DAY);
		assertThat(transaction.getBankReference()).isEqualTo("REF");
		assertThat(transaction.getBankDescription()).isEqualTo("SHOP");
		assertThat(transaction.getDescription()).isEqualTo("Mine");
		assertThat(transaction.getDate()).isEqualTo(DAY.minusDays(3));
		verify(transactionService, never()).create(any(), any());
	}

	@Test
	void createSkipsRowsAlreadyImported() {
		stored(reconciled(bank(transaction(1L, DAY, "10"), DAY, "REF", "SHOP")));

		// The second is its twin: a new one.
		assertThat(service.create(1L, new ImportRequest(null, List.of(request("10", null), request("10", null)))))
				.isEqualTo(new ImportResponse(1, 0, 1));
		verify(transactionService, times(1)).create(any(), any());
	}

	@Test
	void createSkipsARetriedMatch() {
		stored(reconciled(bank(transaction(1L, DAY, "10"), DAY, "REF", "SHOP")));

		assertThat(service.create(1L, new ImportRequest(null, List.of(request("10", 1L)))))
				.isEqualTo(new ImportResponse(0, 0, 1));
	}

	@Test
	void createRejectsInvalidMatches() {
		stored(transaction(1L, DAY, "10"), bank(transaction(2L, DAY, "10"), DAY, "OTHER", "SHOP"));

		// Unknown, another amount, tied to another movement, and the same one twice.
		for (List<ImportRowRequest> rows : List.of(List.of(request("10", 9L)), List.of(request("11", 1L)),
				List.of(request("10", 2L)), List.of(request("10", 1L), request("10", 1L)))) {
			Long id = rows.getLast().transactionId();
			assertRule("import.matchInvalid", Map.of("transactionId", id),
					() -> service.create(1L, new ImportRequest(null, rows)));
		}
		verify(transactionService, never()).create(any(), any());
	}

	private List<ImportRowResponse> preview(StatementRow... rows) {
		when(bacStatementReader.read(FILE)).thenReturn(new Statement("CRC", List.of(rows)));
		return service.preview(1L, ImportFormat.BAC, FILE).rows();
	}

	private void stored(Transaction... transactions) {
		when(transactionRepository.findToImport(eq(1L), any(), any())).thenReturn(List.of(transactions));
	}

	private static void assertRule(String code, Map<String, Object> args, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo(code);
			assertThat(ex.getArgs()).isEqualTo(args);
		});
	}

	private static StatementRow row(String reference, String description, String amount) {
		return new StatementRow(7, DAY, description, TransactionType.OUTFLOW, new BigDecimal(amount), null, null,
				reference, description);
	}

	private static StatementRow custom(String categoryPath) {
		return new StatementRow(7, DAY, "A", TransactionType.OUTFLOW, BigDecimal.ONE, null, categoryPath, null, "A");
	}

	private static ImportRowRequest request(String amount, Long transactionId) {
		return new ImportRowRequest(DAY, "Text", TransactionType.OUTFLOW, new BigDecimal(amount), null, null, "REF",
				"SHOP", transactionId);
	}

	private static Transaction transaction(Long id, LocalDate date, String amount) {
		Transaction transaction = new Transaction();
		transaction.setId(id);
		transaction.setDate(date);
		transaction.setType(TransactionType.OUTFLOW);
		transaction.setAmount(new BigDecimal(amount));
		transaction.setStatus(TransactionStatus.PENDING);
		return transaction;
	}

	private static Transaction bank(Transaction transaction, LocalDate date, String reference, String description) {
		transaction.setBankDate(date);
		transaction.setBankReference(reference);
		transaction.setBankDescription(description);
		return transaction;
	}

	private static Transaction reconciled(Transaction transaction) {
		transaction.setStatus(TransactionStatus.RECONCILED);
		return transaction;
	}

	private static Category category(Long id, String name, Category parent) {
		Category category = new Category();
		category.setId(id);
		category.setName(name);
		category.setParent(parent);
		return category;
	}

	private static Account account() {
		Currency currency = new Currency();
		currency.setCode("CRC");
		Account account = new Account();
		account.setId(1L);
		account.setCurrency(currency);
		return account;
	}
}
