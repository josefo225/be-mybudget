package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.RecurringTransaction;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.RecurringTransactionMapper;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.RecurringTransactionRepository;
import com.shk.mybudget.repository.TransactionRepository;

/**
 * The current user's recurring transactions: rules to create {@code PROJECTED} transactions.
 * Nothing is created automatically: the user saves (or skips) each one, in order, and the rule
 * moves to its following date. Rules:
 * <ul>
 * <li>the account is fixed and must be open to create the rule and to save its transactions;</li>
 * <li>every date is counted from the start date, so a monthly rule from the 31st uses the last
 * day of shorter months and goes back to the 31st;</li>
 * <li>once the next date is past the end date, the rule is finished: it has no next date. A later
 * end date (or none) continues it;</li>
 * <li>changing the rule never changes the transactions already created.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class RecurringTransactionService {

	private static final Logger log = LoggerFactory.getLogger(RecurringTransactionService.class);

	private final RecurringTransactionRepository recurringTransactionRepository;
	private final AccountRepository accountRepository;
	private final TransactionRepository transactionRepository;
	private final TransactionService transactionService;
	private final RecurringTransactionMapper recurringTransactionMapper;
	private final ConfigurationService configurationService;
	private final CurrentUser currentUser;

	public RecurringTransactionService(RecurringTransactionRepository recurringTransactionRepository,
			AccountRepository accountRepository, TransactionRepository transactionRepository,
			TransactionService transactionService, RecurringTransactionMapper recurringTransactionMapper,
			ConfigurationService configurationService, CurrentUser currentUser) {
		this.recurringTransactionRepository = recurringTransactionRepository;
		this.accountRepository = accountRepository;
		this.transactionRepository = transactionRepository;
		this.transactionService = transactionService;
		this.recurringTransactionMapper = recurringTransactionMapper;
		this.configurationService = configurationService;
		this.currentUser = currentUser;
	}

	/**
	 * The rules matching every given filter ({@code null} = any).
	 *
	 * @param description part of the description, ignoring case and accents; blank = any
	 * @param dueUntil    only those whose next date is this day or before
	 */
	public Page<RecurringTransactionResponse> list(Boolean active, Long accountId, String description,
			LocalDate dueUntil, Pageable pageable) {
		String search = description == null || description.isBlank() ? null : description.strip();
		Decimals decimals = configurationService.decimals();
		return recurringTransactionRepository.search(currentUser.id(), active, accountId, search, dueUntil,
				TransactionService.withStableOrder(pageable))
				.map(rule -> toResponse(rule, decimals.roundAmount(rule.getAmount())));
	}

	public RecurringTransactionResponse get(Long id) {
		return toResponse(find(id));
	}

	@Transactional
	public RecurringTransactionResponse create(RecurringTransactionCreateRequest request) {
		Account account = accountRepository.findByIdAndUserId(request.accountId(), currentUser.id())
				.orElseThrow(() -> new BusinessRuleException("account.unknown",
						"Unknown account: " + request.accountId(), Map.of("accountId", request.accountId())));
		TransactionService.checkOpen(account);
		checkDates(request.startDate(), request.endDate());
		RecurringTransaction rule = recurringTransactionMapper.toEntity(request);
		rule.setAccount(account);
		setCategory(rule, request.categoryId());
		rule.setAmount(request.amount().setScale(Decimals.MAX_AMOUNT));
		rule.setNextDate(request.startDate());
		rule.setActive(true);
		RecurringTransaction saved = recurringTransactionRepository.save(rule);
		log.info("Recurring transaction created: id={}, accountId={}", saved.getId(), account.getId());
		return toResponse(saved);
	}

	/**
	 * Another start date restarts the rule from it. Another frequency alone continues with its
	 * first date that isn't before the current next date.
	 */
	@Transactional
	public RecurringTransactionResponse update(Long id, RecurringTransactionUpdateRequest request) {
		RecurringTransaction rule = find(id);
		checkVersion(rule, request.version());
		checkDates(request.startDate(), request.endDate());
		setCategory(rule, request.categoryId());
		if (!request.startDate().equals(rule.getStartDate())) {
			rule.setNextDate(request.startDate());
		} else if (request.frequency() != rule.getFrequency()) {
			rule.setNextDate(firstDateAfter(rule.getNextDate().minusDays(1), request.startDate(), request.frequency()));
		}
		recurringTransactionMapper.update(request, rule);
		rule.setAmount(request.amount().setScale(Decimals.MAX_AMOUNT));
		RecurringTransactionResponse response = save(rule);
		log.info("Recurring transaction updated: id={}", id);
		return response;
	}

	@Transactional
	public RecurringTransactionResponse changeActive(Long id, RecurringTransactionActiveRequest request) {
		RecurringTransaction rule = find(id);
		checkVersion(rule, request.version());
		rule.setActive(request.active());
		RecurringTransactionResponse response = save(rule);
		log.info("Recurring transaction {}: id={}", request.active() ? "reopened" : "closed", id);
		return response;
	}

	/**
	 * Creates the rule's next transaction and moves the rule to its following date, or returns the
	 * transaction already created with the same key (a client retry; the rule doesn't move again).
	 */
	@Transactional
	public TransactionResponse saveNext(Long id, UUID idempotencyKey, RecurringTransactionSaveRequest request) {
		RecurringTransaction rule = find(id);
		// Before the version check: the first request already changed the rule's version.
		Optional<Transaction> existing = transactionRepository
				.findByAccountIdAndIdempotencyKey(rule.getAccount().getId(), idempotencyKey);
		if (existing.isPresent()) {
			log.info("Transaction already created: id={}", existing.get().getId());
			return transactionService.toResponse(existing.get());
		}
		checkVersion(rule, request.version());
		checkHasNext(rule);
		BigDecimal amount = request.amount() == null ? rule.getAmount() : request.amount();
		Long categoryId = rule.getCategory() == null ? null : rule.getCategory().getId();
		TransactionResponse transaction = transactionService.create(idempotencyKey,
				new TransactionCreateRequest(rule.getAccount().getId(), rule.getNextDate(), rule.getDescription(),
						rule.getType(), amount, request.exchangeRate(), categoryId, TransactionStatus.PROJECTED, null,
						null, null));
		moveToFollowingDate(rule);
		recurringTransactionRepository.saveAndFlush(rule);
		log.info("Recurring transaction saved: id={}, transactionId={}", id, transaction.id());
		return transaction;
	}

	/** Moves the rule to its following date without creating a transaction. */
	@Transactional
	public RecurringTransactionResponse skip(Long id, RecurringTransactionSkipRequest request) {
		RecurringTransaction rule = find(id);
		checkVersion(rule, request.version());
		checkHasNext(rule);
		moveToFollowingDate(rule);
		RecurringTransactionResponse response = save(rule);
		log.info("Recurring transaction skipped: id={}", id);
		return response;
	}

	private RecurringTransaction find(Long id) {
		return recurringTransactionRepository.findByIdAndAccountUserId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("RecurringTransaction", id));
	}

	/** The client must send the version it loaded; otherwise someone changed it meanwhile. */
	private static void checkVersion(RecurringTransaction rule, long requestVersion) {
		if (rule.getVersion() != requestVersion) {
			throw new ObjectOptimisticLockingFailureException(RecurringTransaction.class, rule.getId());
		}
	}

	private static void checkDates(LocalDate startDate, LocalDate endDate) {
		if (endDate != null && endDate.isBefore(startDate)) {
			throw new BusinessRuleException("recurringTransaction.endBeforeStart",
					"The end date can't be before the start date", Map.of());
		}
	}

	private static void checkHasNext(RecurringTransaction rule) {
		if (!rule.isActive()) {
			throw new BusinessRuleException("recurringTransaction.inactive", "The recurring transaction is closed",
					Map.of());
		}
		if (isFinished(rule)) {
			throw new BusinessRuleException("recurringTransaction.finished",
					"The recurring transaction has no more dates", Map.of());
		}
	}

	private static boolean isFinished(RecurringTransaction rule) {
		return rule.getEndDate() != null && rule.getNextDate().isAfter(rule.getEndDate());
	}

	/** Only a new category must be open: the current one may have been closed since. */
	private void setCategory(RecurringTransaction rule, Long categoryId) {
		if (categoryId == null) {
			rule.setCategory(null);
		} else if (rule.getCategory() == null || !rule.getCategory().getId().equals(categoryId)) {
			rule.setCategory(transactionService.openCategory(categoryId));
		}
	}

	private static void moveToFollowingDate(RecurringTransaction rule) {
		rule.setNextDate(firstDateAfter(rule.getNextDate(), rule.getStartDate(), rule.getFrequency()));
	}

	/**
	 * The rule's first date after {@code date}. It adds whole periods to the start date, never to
	 * the previous date: Jan 31, Feb 28, Mar 31.
	 */
	private static LocalDate firstDateAfter(LocalDate date, LocalDate startDate, RecurrenceFrequency frequency) {
		ChronoUnit unit = switch (frequency) {
			case DAILY -> ChronoUnit.DAYS;
			case WEEKLY -> ChronoUnit.WEEKS;
			case MONTHLY -> ChronoUnit.MONTHS;
			case YEARLY -> ChronoUnit.YEARS;
		};
		long periods = Math.max(0, unit.between(startDate, date));
		LocalDate next = startDate.plus(periods, unit);
		while (!next.isAfter(date)) {
			periods++;
			next = startDate.plus(periods, unit);
		}
		return next;
	}

	/** Flushes so the response carries the new version. */
	private RecurringTransactionResponse save(RecurringTransaction rule) {
		return toResponse(recurringTransactionRepository.saveAndFlush(rule));
	}

	/** A single rule: the amount exactly as stored, since the client edits it. */
	private RecurringTransactionResponse toResponse(RecurringTransaction rule) {
		return toResponse(rule, rule.getAmount());
	}

	private RecurringTransactionResponse toResponse(RecurringTransaction rule, BigDecimal amount) {
		return recurringTransactionMapper.toResponse(rule, amount, isFinished(rule) ? null : rule.getNextDate());
	}
}
