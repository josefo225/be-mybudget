package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.ImportFormat;
import com.shk.mybudget.dto.request.ImportRequest;
import com.shk.mybudget.dto.request.ImportRowRequest;
import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.response.ImportMatchResponse;
import com.shk.mybudget.dto.response.ImportPreviewResponse;
import com.shk.mybudget.dto.response.ImportResponse;
import com.shk.mybudget.dto.response.ImportRowResponse;
import com.shk.mybudget.dto.response.ImportRowStatus;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.ImportMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.TransactionRepository;

/**
 * Imports a bank's file into one of the current user's accounts, in two steps: the preview reads the
 * file and suggests what to do with each row, saving nothing; then the user sends back the rows to
 * save. Everything imported ends {@code RECONCILED}: the bank confirms it.
 * <p>
 * A row was already imported when a {@code RECONCILED} transaction has its bank date, reference, description, type and
 * amount (all of them: banks repeat references, e.g. for all the card purchases of a day). Equal rows
 * are counted, so two identical purchases are two transactions. Otherwise it can be an existing
 * transaction with the same type and amount: one with the same bank reference or description, or one
 * with a near date.
 */
@Service
@Transactional(readOnly = true)
public class ImportService {

	/** How far the dates of a row and its transaction can be when only the amount matches. */
	private static final int NEAR_DAYS = 5;
	/** The same, when the bank reference or description matches too. */
	private static final int MAX_DAYS = 30;

	private static final Logger log = LoggerFactory.getLogger(ImportService.class);

	private final AccountRepository accountRepository;
	private final TransactionRepository transactionRepository;
	private final CategoryRepository categoryRepository;
	private final TransactionService transactionService;
	private final BacStatementReader bacStatementReader;
	private final CustomStatementReader customStatementReader;
	private final ImportMapper importMapper;
	private final CurrentUser currentUser;

	ImportService(AccountRepository accountRepository, TransactionRepository transactionRepository,
			CategoryRepository categoryRepository, TransactionService transactionService,
			BacStatementReader bacStatementReader, CustomStatementReader customStatementReader,
			ImportMapper importMapper, CurrentUser currentUser) {
		this.accountRepository = accountRepository;
		this.transactionRepository = transactionRepository;
		this.categoryRepository = categoryRepository;
		this.transactionService = transactionService;
		this.bacStatementReader = bacStatementReader;
		this.customStatementReader = customStatementReader;
		this.importMapper = importMapper;
		this.currentUser = currentUser;
	}

	/** What the bank says about a movement: two rows with the same one are the same movement or twins. */
	private record Movement(LocalDate date, String reference, String description, TransactionType type,
			BigDecimal amount) {

		static Movement of(LocalDate date, String reference, String description, TransactionType type,
				BigDecimal amount) {
			return new Movement(date, normalize(reference), normalize(description), type, amount.stripTrailingZeros());
		}

		static Movement of(StatementRow row) {
			return of(row.date(), row.bankReference(), row.bankDescription(), row.type(), row.amount());
		}

		static Movement of(ImportRowRequest row) {
			return of(row.date(), row.bankReference(), row.bankDescription(), row.type(), row.amount());
		}

		static Movement of(Transaction transaction) {
			return of(transaction.getBankDate(), transaction.getBankReference(), transaction.getBankDescription(),
					transaction.getType(), transaction.getAmount());
		}
	}

	/** A transaction that can be a row of the file. */
	private record Match(int row, Transaction transaction, boolean sameBankData, long days) {

		static final Comparator<Match> MOST_LIKELY_FIRST = Comparator
				.comparing((Match match) -> !match.sameBankData())
				.thenComparing(Match::days)
				.thenComparing(Match::row)
				.thenComparing(match -> match.transaction().getId());
	}

	public ImportPreviewResponse preview(Long accountId, ImportFormat format, byte[] file) {
		Account account = accountRepository.findByIdAndUserId(accountId, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Account", accountId));
		TransactionService.checkOpen(account);
		Statement statement = switch (format) {
			case BAC -> bacStatementReader.read(file);
			case CUSTOM -> customStatementReader.read(file);
		};
		checkCurrency(statement, account);
		List<StatementRow> rows = statement.rows();
		if (rows.isEmpty()) {
			throw new BusinessRuleException("import.empty", "The file has no transactions", Map.of());
		}
		List<Category> categories = categories(rows);
		List<Transaction> transactions = findTransactions(accountId, rows.stream().map(StatementRow::date).toList());
		List<Movement> movements = rows.stream().map(Movement::of).toList();
		Set<Integer> imported = takeImported(movements, transactions);
		Map<Integer, List<Match>> matches = matches(movements, imported, transactions);
		Map<Integer, Long> suggested = suggest(matches);

		List<ImportRowResponse> responses = new ArrayList<>();
		for (int i = 0; i < rows.size(); i++) {
			Long transactionId = suggested.get(i);
			ImportRowStatus status = ImportRowStatus.NEW;
			if (imported.contains(i)) {
				status = ImportRowStatus.IMPORTED;
			} else if (transactionId != null) {
				status = ImportRowStatus.MATCHED;
			}
			List<ImportMatchResponse> rowMatches = matches.getOrDefault(i, List.of()).stream()
					.map(match -> importMapper.toMatch(match.transaction()))
					.toList();
			responses.add(importMapper.toRow(rows.get(i), categories.get(i), status, transactionId, rowMatches));
		}
		return new ImportPreviewResponse(responses);
	}

	/**
	 * Saves the rows, all or none. The ones already imported are skipped, so a client retry never
	 * creates duplicates; the account stays locked, so neither do two imports at the same time.
	 */
	@Transactional
	public ImportResponse create(Long accountId, ImportRequest request) {
		Account account = accountRepository.findAndLock(accountId, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Account", accountId));
		TransactionService.checkOpen(account);
		List<ImportRowRequest> rows = request.rows();
		List<Transaction> transactions = findTransactions(accountId,
				rows.stream().map(ImportRowRequest::date).toList());
		List<Movement> movements = rows.stream().map(Movement::of).toList();
		Set<Integer> imported = takeImported(movements, transactions);
		Map<Long, Transaction> free = transactions.stream()
				.collect(Collectors.toMap(Transaction::getId, Function.identity()));

		// The matches first: creating runs queries, and they would save half-checked changes.
		int matched = 0;
		for (int i = 0; i < rows.size(); i++) {
			Long transactionId = rows.get(i).transactionId();
			if (transactionId != null && !imported.contains(i)) {
				// Removed, so two rows can't be the same transaction.
				reconcile(transactionId, free.remove(transactionId), movements.get(i), rows.get(i));
				matched++;
			}
		}
		int created = 0;
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i).transactionId() == null && !imported.contains(i)) {
				createTransaction(accountId, rows.get(i), request.exchangeRate());
				created++;
			}
		}
		log.info("Import saved: accountId={} ({} created, {} matched, {} skipped)", accountId, created, matched,
				imported.size());
		return new ImportResponse(created, matched, imported.size());
	}

	private static void checkCurrency(Statement statement, Account account) {
		String accountCurrency = account.getCurrency().getCode();
		if (statement.currencyCode() != null && !statement.currencyCode().equals(accountCurrency)) {
			throw new BusinessRuleException("import.currencyMismatch",
					"The file is in " + statement.currencyCode() + " and the account in " + accountCurrency,
					Map.of("fileCurrency", statement.currencyCode(), "accountCurrency", accountCurrency));
		}
	}

	/** Every transaction that can be one of the rows with these dates: never the initial balance. */
	private List<Transaction> findTransactions(Long accountId, Collection<LocalDate> dates) {
		LocalDate first = dates.stream().min(Comparator.naturalOrder()).orElseThrow();
		LocalDate last = dates.stream().max(Comparator.naturalOrder()).orElseThrow();
		return transactionRepository.findToImport(accountId, first.minusDays(MAX_DAYS), last.plusDays(MAX_DAYS))
				.stream()
				.filter(transaction -> transaction.getStatus() != TransactionStatus.INITIAL)
				.collect(Collectors.toCollection(ArrayList::new));
	}

	/** The rows already imported. Takes their transactions out of the list, one for each row. */
	private static Set<Integer> takeImported(List<Movement> movements, List<Transaction> transactions) {
		Map<Movement, List<Transaction>> byMovement = transactions.stream()
				.filter(transaction -> transaction.getStatus() == TransactionStatus.RECONCILED
						&& transaction.getBankDate() != null)
				.collect(Collectors.groupingBy(Movement::of));
		Set<Integer> imported = new HashSet<>();
		Set<Transaction> taken = new HashSet<>();
		for (int i = 0; i < movements.size(); i++) {
			List<Transaction> same = byMovement.get(movements.get(i));
			if (same != null && !same.isEmpty()) {
				taken.add(same.removeFirst());
				imported.add(i);
			}
		}
		transactions.removeAll(taken);
		return imported;
	}

	/** For each row that isn't imported, the transactions it can be, the most likely first. */
	private static Map<Integer, List<Match>> matches(List<Movement> movements, Set<Integer> imported,
			List<Transaction> transactions) {
		Map<Integer, List<Match>> matches = new LinkedHashMap<>();
		for (int i = 0; i < movements.size(); i++) {
			if (imported.contains(i)) {
				continue;
			}
			List<Match> rowMatches = new ArrayList<>();
			for (Transaction transaction : transactions) {
				if (canBe(movements.get(i), transaction)) {
					Match match = match(i, movements.get(i), transaction);
					if (match.days() <= (match.sameBankData() ? MAX_DAYS : NEAR_DAYS)) {
						rowMatches.add(match);
					}
				}
			}
			rowMatches.sort(Match.MOST_LIKELY_FIRST);
			matches.put(i, rowMatches);
		}
		return matches;
	}

	/** Each transaction is suggested for one row only: the one it matches best. */
	private static Map<Integer, Long> suggest(Map<Integer, List<Match>> matches) {
		Map<Integer, Long> suggested = new HashMap<>();
		Set<Long> used = new HashSet<>();
		matches.values().stream().flatMap(List::stream).sorted(Match.MOST_LIKELY_FIRST).forEach(match -> {
			Long id = match.transaction().getId();
			if (!suggested.containsKey(match.row()) && used.add(id)) {
				suggested.put(match.row(), id);
			}
		});
		return suggested;
	}

	private static Match match(int row, Movement movement, Transaction transaction) {
		Movement bank = Movement.of(transaction);
		boolean sameBankData = (bank.reference() != null && bank.reference().equals(movement.reference()))
				|| (bank.description() != null && bank.description().equals(movement.description()));
		return new Match(row, transaction, sameBankData,
				Math.abs(ChronoUnit.DAYS.between(transaction.getDate(), movement.date())));
	}

	/** Same type and amount, and not already tied to another movement of the bank. */
	private static boolean canBe(Movement movement, Transaction transaction) {
		if (transaction.getType() != movement.type() || transaction.getAmount().compareTo(movement.amount()) != 0) {
			return false;
		}
		Movement bank = Movement.of(transaction);
		if (bank.reference() != null) {
			return bank.reference().equals(movement.reference());
		}
		return (bank.description() == null || bank.description().equals(movement.description()))
				&& (bank.date() == null || bank.date().equals(movement.date()));
	}

	/**
	 * The user recorded this movement: it gets the bank's data and becomes {@code RECONCILED}. The
	 * rest stays as the user wrote it. Also for one already reconciled by hand, and for one side of a
	 * transfer (each side has its own status).
	 */
	private static void reconcile(Long id, Transaction transaction, Movement movement, ImportRowRequest row) {
		if (transaction == null || !canBe(movement, transaction)) {
			throw new BusinessRuleException("import.matchInvalid",
					"The transaction can't be matched with this row: " + id, Map.of("transactionId", id));
		}
		transaction.setBankDate(row.date());
		transaction.setBankReference(row.bankReference());
		transaction.setBankDescription(row.bankDescription());
		transaction.setStatus(TransactionStatus.RECONCILED);
	}

	private void createTransaction(Long accountId, ImportRowRequest row, BigDecimal exchangeRate) {
		transactionService.create(UUID.randomUUID(), new TransactionCreateRequest(accountId, row.date(),
				row.description(), row.type(), row.amount(),
				row.exchangeRate() == null ? exchangeRate : row.exchangeRate(), row.categoryId(),
				TransactionStatus.RECONCILED, row.date(), row.bankReference(), row.bankDescription()));
	}

	/** Each row's category, by its path; {@code null} for a row without one. */
	private List<Category> categories(List<StatementRow> rows) {
		if (rows.stream().allMatch(row -> row.categoryPath() == null)) {
			return rows.stream().map(row -> (Category) null).toList();
		}
		Map<Long, Category> byId = categoryRepository.findByUserId(currentUser.id()).stream()
				.collect(Collectors.toMap(Category::getId, Function.identity()));
		// Names can differ only in upper and lower case: any of them will do.
		Map<String, Category> byPath = byId.values().stream()
				.filter(Category::isActive)
				.collect(Collectors.toMap(category -> path(category, byId), Function.identity(), (one, other) -> one));
		List<Category> categories = new ArrayList<>();
		for (StatementRow row : rows) {
			Category category = null;
			if (row.categoryPath() != null) {
				category = byPath.get(normalize(row.categoryPath().replaceAll("\\s*>\\s*", " > ")));
				if (category == null) {
					throw Statement.invalidRow(row.line(), "category");
				}
			}
			categories.add(category);
		}
		return categories;
	}

	private static String path(Category category, Map<Long, Category> byId) {
		String name = normalize(category.getName());
		return category.getParent() == null ? name : path(byId.get(category.getParent().getId()), byId) + " > " + name;
	}

	/** Ignores case and repeated spaces: the user may have typed the bank's text by hand. */
	private static String normalize(String text) {
		return text == null ? null : text.replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
	}
}
