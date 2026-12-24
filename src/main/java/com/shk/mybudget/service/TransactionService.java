package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionStatusRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.request.TransactionVersionRequest;
import com.shk.mybudget.dto.request.TransactionsStatusRequest;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.TransactionMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CategoryRepository;
import com.shk.mybudget.repository.TransactionRepository;

/**
 * The current user's transactions. Rules:
 * <ul>
 * <li>a closed account is read-only, and a transaction never changes account;</li>
 * <li>an {@code INITIAL} transaction is the account's initial balance: one per account, without
 * a category, and its status never changes (nor does another one become {@code INITIAL});</li>
 * <li>a {@code RECONCILED} transaction can't be edited or deleted, only change its status;</li>
 * <li>the two transactions of a transfer are edited and deleted together ({@link TransferService});
 * here they only change status, each on its own;</li>
 * <li>a category is optional; a new one must be open;</li>
 * <li>the exchange rate is 1 when the account is in the base currency, otherwise required.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class TransactionService {

	private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

	private final TransactionRepository transactionRepository;
	private final AccountRepository accountRepository;
	private final CategoryRepository categoryRepository;
	private final CategoryService categoryService;
	private final ConfigurationService configurationService;
	private final TransactionMapper transactionMapper;
	private final CurrentUser currentUser;

	public TransactionService(TransactionRepository transactionRepository, AccountRepository accountRepository,
			CategoryRepository categoryRepository, CategoryService categoryService,
			ConfigurationService configurationService, TransactionMapper transactionMapper, CurrentUser currentUser) {
		this.transactionRepository = transactionRepository;
		this.accountRepository = accountRepository;
		this.categoryRepository = categoryRepository;
		this.categoryService = categoryService;
		this.configurationService = configurationService;
		this.transactionMapper = transactionMapper;
		this.currentUser = currentUser;
	}

	/**
	 * The transactions matching every given filter ({@code null} = any), with their numbers
	 * rounded to the user's decimals.
	 *
	 * @param categoryId     the category or any of its descendants
	 * @param uncategorized  {@code true} = only those that still need a category
	 * @param includeInitial {@code true} = also the {@code INITIAL} ones (initial balances), which
	 *                       are left out unless asked for; only with an {@code accountId} (the
	 *                       account detail), ignored without one
	 * @param dateFrom       first date, included
	 * @param dateTo         last date, included
	 * @param description    part of the description, the bank description or the bank reference,
	 *                       ignoring case and accents; blank = any
	 */
	public Page<TransactionResponse> list(Long accountId, Long categoryId, boolean uncategorized,
			boolean includeInitial, TransactionType type, TransactionStatus status, LocalDate dateFrom,
			LocalDate dateTo, String description, Pageable pageable) {
		Set<Long> categoryIds = categoryId == null ? null : categoryService.branchIds(categoryId);
		String search = description == null || description.isBlank() ? null : description.strip();
		Decimals decimals = configurationService.decimals();
		return transactionRepository.search(currentUser.id(), accountId, categoryIds, uncategorized,
				includeInitial && accountId != null, type, status, dateFrom, dateTo, search, withStableOrder(pageable))
				.map(transaction -> transactionMapper.toResponse(transaction,
						decimals.roundAmount(transaction.getAmount()), decimals.roundRate(transaction.getExchangeRate()),
						baseAmount(transaction, decimals)));
	}

	public TransactionResponse get(Long id) {
		return toResponse(find(id));
	}

	/**
	 * Creates a transaction, or returns the one already created in the account with the same
	 * key (a client retry).
	 */
	@Transactional
	public TransactionResponse create(UUID idempotencyKey, TransactionCreateRequest request) {
		Account account = accountRepository.findByIdAndUserId(request.accountId(), currentUser.id())
				.orElseThrow(() -> new BusinessRuleException("account.unknown",
						"Unknown account: " + request.accountId(), Map.of("accountId", request.accountId())));
		Optional<Transaction> existing = transactionRepository.findByAccountIdAndIdempotencyKey(account.getId(),
				idempotencyKey);
		if (existing.isPresent()) {
			log.info("Transaction already created: id={}", existing.get().getId());
			return toResponse(existing.get());
		}
		checkOpen(account);
		if (request.status() == TransactionStatus.INITIAL
				&& transactionRepository.existsByAccountIdAndStatus(account.getId(), TransactionStatus.INITIAL)) {
			throw new BusinessRuleException("transaction.initialExists",
					"The account already has an initial balance", Map.of("accountId", account.getId()));
		}
		Transaction transaction = transactionMapper.toEntity(request);
		transaction.setAccount(account);
		transaction.setIdempotencyKey(idempotencyKey);
		setCategory(transaction, request.categoryId());
		setNumbers(transaction, request.exchangeRate());
		Transaction saved = transactionRepository.save(transaction);
		log.info("Transaction created: id={}, accountId={}", saved.getId(), account.getId());
		return toResponse(saved);
	}

	@Transactional
	public TransactionResponse update(Long id, TransactionUpdateRequest request) {
		Transaction transaction = find(id);
		checkVersion(transaction, request.version());
		checkNotTransfer(transaction);
		checkOpen(transaction.getAccount());
		checkNotReconciled(transaction);
		setCategory(transaction, request.categoryId());
		transactionMapper.update(request, transaction);
		setNumbers(transaction, request.exchangeRate());
		TransactionResponse response = save(transaction);
		log.info("Transaction updated: id={}", id);
		return response;
	}

	@Transactional
	public TransactionResponse changeStatus(Long id, TransactionStatusRequest request) {
		Transaction transaction = find(id);
		checkVersion(transaction, request.version());
		checkOpen(transaction.getAccount());
		checkInitialFixed(transaction, request.status());
		transaction.setStatus(request.status());
		TransactionResponse response = save(transaction);
		log.info("Transaction status changed: id={}, status={}", id, request.status());
		return response;
	}

	/**
	 * Gives the same status to several transactions, all or none. One that already has it is left
	 * as it is, whatever its version, so a retry after a lost answer succeeds.
	 *
	 * @return all of them, in the request's order
	 */
	@Transactional
	public List<TransactionResponse> changeStatuses(TransactionsStatusRequest request) {
		Set<Long> ids = new HashSet<>();
		for (TransactionVersionRequest item : request.transactions()) {
			if (!ids.add(item.id())) {
				throw new BusinessRuleException("transaction.repeated",
						"The transaction is more than once in the request: " + item.id(), Map.of("id", item.id()));
			}
		}
		Map<Long, Transaction> found = transactionRepository.findByIdInAndAccountUserId(ids, currentUser.id())
				.stream().collect(Collectors.toMap(Transaction::getId, Function.identity()));
		List<Transaction> transactions = new ArrayList<>();
		List<Transaction> toChange = new ArrayList<>();
		for (TransactionVersionRequest item : request.transactions()) {
			Transaction transaction = found.get(item.id());
			if (transaction == null) {
				throw new ResourceNotFoundException("Transaction", item.id());
			}
			transactions.add(transaction);
			if (transaction.getStatus() != request.status()) {
				checkVersion(transaction, item.version());
				checkOpen(transaction.getAccount());
				checkInitialFixed(transaction, request.status());
				toChange.add(transaction);
			}
		}
		toChange.forEach(transaction -> transaction.setStatus(request.status()));
		// Flushes so the response carries the new versions.
		transactionRepository.saveAllAndFlush(toChange);
		log.info("Transaction statuses changed: ids={}, status={}",
				toChange.stream().map(Transaction::getId).toList(), request.status());
		Decimals decimals = configurationService.decimals();
		return transactions.stream().map(transaction -> toResponse(transaction, decimals)).toList();
	}

	@Transactional
	public void delete(Long id) {
		Transaction transaction = find(id);
		checkNotTransfer(transaction);
		checkOpen(transaction.getAccount());
		checkNotReconciled(transaction);
		transactionRepository.delete(transaction);
		log.info("Transaction deleted: id={}", id);
	}

	private Transaction find(Long id) {
		return transactionRepository.findByIdAndAccountUserId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Transaction", id));
	}

	/** Many transactions share a date: without the id, rows could repeat or be missed between pages. */
	static Pageable withStableOrder(Pageable pageable) {
		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
				pageable.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
	}

	private static void checkNotTransfer(Transaction transaction) {
		if (transaction.getTransferTransactionId() != null) {
			throw new BusinessRuleException("transaction.partOfTransfer",
					"The transaction is part of a transfer: edit or delete the transfer", Map.of());
		}
	}

	private static void checkInitialFixed(Transaction transaction, TransactionStatus newStatus) {
		if (transaction.getStatus() != newStatus && (transaction.getStatus() == TransactionStatus.INITIAL
				|| newStatus == TransactionStatus.INITIAL)) {
			throw new BusinessRuleException("transaction.initialStatusFixed",
					"A transaction can't change to or from INITIAL", Map.of());
		}
	}

	static void checkOpen(Account account) {
		if (!account.isActive()) {
			throw new BusinessRuleException("account.inactive", "The account is closed: " + account.getId(),
					Map.of("accountId", account.getId()));
		}
	}

	static void checkNotReconciled(Transaction transaction) {
		if (transaction.getStatus() == TransactionStatus.RECONCILED) {
			throw new BusinessRuleException("transaction.reconciled",
					"A reconciled transaction can't be edited or deleted", Map.of());
		}
	}

	/** The client must send the version it loaded; otherwise someone changed it meanwhile. */
	static void checkVersion(Transaction transaction, long requestVersion) {
		if (transaction.getVersion() != requestVersion) {
			throw new ObjectOptimisticLockingFailureException(Transaction.class, transaction.getId());
		}
	}

	/** Only a new category must be open: the current one may have been closed since. */
	private void setCategory(Transaction transaction, Long categoryId) {
		if (categoryId == null) {
			transaction.setCategory(null);
			return;
		}
		if (transaction.getStatus() == TransactionStatus.INITIAL) {
			throw new BusinessRuleException("transaction.initialCategory",
					"An initial balance can't have a category", Map.of());
		}
		if (transaction.getCategory() != null && transaction.getCategory().getId().equals(categoryId)) {
			return;
		}
		transaction.setCategory(openCategory(categoryId));
	}

	/** A category sent in a request body: it must be the user's and open. */
	public Category openCategory(Long categoryId) {
		Category category = categoryRepository.findByIdAndUserId(categoryId, currentUser.id())
				.orElseThrow(() -> new BusinessRuleException("category.unknown", "Unknown category: " + categoryId,
						Map.of("categoryId", categoryId)));
		if (!category.isActive()) {
			throw new BusinessRuleException("category.inactive", "The category is closed: " + categoryId,
					Map.of("categoryId", categoryId));
		}
		return category;
	}

	/**
	 * The exchange rate, and both numbers with their column's scale (validation allows no more
	 * decimals), so the response is the same as when they are read back.
	 */
	private void setNumbers(Transaction transaction, BigDecimal requestRate) {
		String accountCurrency = transaction.getAccount().getCurrency().getCode();
		BigDecimal rate = requestRate;
		if (configurationService.baseCurrency().getCode().equals(accountCurrency)) {
			rate = BigDecimal.ONE;
		} else if (rate == null) {
			throw new BusinessRuleException("transaction.exchangeRateRequired",
					"The exchange rate is required: the account's currency is " + accountCurrency,
					Map.of("currencyCode", accountCurrency));
		}
		transaction.setExchangeRate(rate.setScale(Decimals.MAX_RATE));
		transaction.setAmount(transaction.getAmount().setScale(Decimals.MAX_AMOUNT));
	}

	/** Flushes so the response carries the new version. */
	private TransactionResponse save(Transaction transaction) {
		return toResponse(transactionRepository.saveAndFlush(transaction));
	}

	/** A single transaction: amount and rate exactly as stored, since the client edits them. */
	public TransactionResponse toResponse(Transaction transaction) {
		return toResponse(transaction, configurationService.decimals());
	}

	private TransactionResponse toResponse(Transaction transaction, Decimals decimals) {
		return transactionMapper.toResponse(transaction, transaction.getAmount(), transaction.getExchangeRate(),
				baseAmount(transaction, decimals));
	}

	private static BigDecimal baseAmount(Transaction transaction, Decimals decimals) {
		return decimals.roundAmount(transaction.getAmount().multiply(transaction.getExchangeRate()));
	}
}
