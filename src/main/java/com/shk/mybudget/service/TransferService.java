package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.TransferCreateRequest;
import com.shk.mybudget.dto.request.TransferUpdateRequest;
import com.shk.mybudget.dto.response.TransferResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.TransactionRepository;

/**
 * Transfers between two of the current user's accounts: an {@code OUTFLOW} and an
 * {@code INFLOW}, each pointing to the other, always created, edited and deleted together.
 * <p>
 * Both amounts are given and stored as sent. The rate between them is never stored: when it is
 * sent, it only has to match the amounts. Each transaction's own exchange rate (to the base
 * currency) is worked out from the amounts, so both are worth the same in the base currency.
 */
@Service
@Transactional(readOnly = true)
public class TransferService {

	/** How far {@code fromAmount * rate} can be from {@code toAmount}, in the destination's currency. */
	private static final BigDecimal RATE_TOLERANCE = BigDecimal.ONE;
	/** The exchange rate column is NUMERIC(19,6): 13 digits before the decimal point. */
	private static final BigDecimal RATE_LIMIT = BigDecimal.TEN.pow(13);
	/** The exchange rate of both sides when neither account is in the base currency. */
	private static final BigDecimal NO_RATE = BigDecimal.ZERO.setScale(Decimals.MAX_RATE);

	private static final Logger log = LoggerFactory.getLogger(TransferService.class);

	private final TransactionRepository transactionRepository;
	private final AccountRepository accountRepository;
	private final TransactionService transactionService;
	private final ConfigurationService configurationService;
	private final CurrentUser currentUser;

	public TransferService(TransactionRepository transactionRepository, AccountRepository accountRepository,
			TransactionService transactionService, ConfigurationService configurationService, CurrentUser currentUser) {
		this.transactionRepository = transactionRepository;
		this.accountRepository = accountRepository;
		this.transactionService = transactionService;
		this.configurationService = configurationService;
		this.currentUser = currentUser;
	}

	/** The two transactions of a transfer. */
	private record Transfer(Transaction from, Transaction to) {
	}

	/** @param id the id of either of the two transactions */
	public TransferResponse get(Long id) {
		return toResponse(find(id));
	}

	/**
	 * Creates both transactions, or returns the transfer already created from the same account
	 * with the same key (a client retry). The key is stored in the source transaction.
	 */
	@Transactional
	public TransferResponse create(UUID idempotencyKey, TransferCreateRequest request) {
		if (request.fromAccountId().equals(request.toAccountId())) {
			throw new BusinessRuleException("transfer.sameAccount", "The accounts must be different", Map.of());
		}
		Account fromAccount = account(request.fromAccountId());
		Account toAccount = account(request.toAccountId());
		Optional<Transaction> existing = transactionRepository
				.findByAccountIdAndIdempotencyKey(fromAccount.getId(), idempotencyKey)
				.filter(transaction -> transaction.getTransferTransactionId() != null);
		if (existing.isPresent()) {
			log.info("Transfer already created: fromId={}", existing.get().getId());
			return get(existing.get().getId());
		}
		TransactionService.checkOpen(fromAccount);
		TransactionService.checkOpen(toAccount);
		if (request.status() == TransactionStatus.INITIAL) {
			throw new BusinessRuleException("transfer.initialStatus", "A transfer can't be an initial balance", Map.of());
		}
		Transaction from = transaction(fromAccount, TransactionType.OUTFLOW, request);
		from.setIdempotencyKey(idempotencyKey);
		Transaction to = transaction(toAccount, TransactionType.INFLOW, request);
		Transfer transfer = new Transfer(from, to);
		setAmounts(transfer, request.fromAmount(), request.toAmount(), request.rate());
		transactionRepository.save(from);
		to.setTransferTransactionId(from.getId());
		transactionRepository.save(to);
		from.setTransferTransactionId(to.getId());
		// Flushes so the response carries the version after linking them.
		transactionRepository.saveAndFlush(from);
		log.info("Transfer created: fromId={}, toId={}", from.getId(), to.getId());
		return toResponse(transfer);
	}

	/** Changes the date, the description and both amounts, on both sides. */
	@Transactional
	public TransferResponse update(Long id, TransferUpdateRequest request) {
		Transfer transfer = find(id);
		TransactionService.checkVersion(transfer.from(), request.fromVersion());
		TransactionService.checkVersion(transfer.to(), request.toVersion());
		checkEditable(transfer);
		setAmounts(transfer, request.fromAmount(), request.toAmount(), request.rate());
		for (Transaction side : List.of(transfer.from(), transfer.to())) {
			side.setDate(request.date());
			side.setDescription(request.description());
		}
		transactionRepository.saveAndFlush(transfer.from());
		transactionRepository.saveAndFlush(transfer.to());
		log.info("Transfer updated: fromId={}, toId={}", transfer.from().getId(), transfer.to().getId());
		return toResponse(transfer);
	}

	@Transactional
	public void delete(Long id) {
		Transfer transfer = find(id);
		checkEditable(transfer);
		// They point to each other: one link must go before the rows can be deleted.
		transfer.from().setTransferTransactionId(null);
		transactionRepository.saveAndFlush(transfer.from());
		transactionRepository.delete(transfer.to());
		transactionRepository.delete(transfer.from());
		log.info("Transfer deleted: fromId={}, toId={}", transfer.from().getId(), transfer.to().getId());
	}

	private Transfer find(Long id) {
		Transaction one = transactionRepository.findByIdAndAccountUserId(id, currentUser.id())
				.filter(transaction -> transaction.getTransferTransactionId() != null)
				.orElseThrow(() -> new ResourceNotFoundException("Transfer", id));
		Transaction other = transactionRepository
				.findByIdAndAccountUserId(one.getTransferTransactionId(), currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Transfer", id));
		return one.getType() == TransactionType.OUTFLOW ? new Transfer(one, other) : new Transfer(other, one);
	}

	private Account account(Long id) {
		return accountRepository.findByIdAndUserId(id, currentUser.id())
				.orElseThrow(() -> new BusinessRuleException("account.unknown", "Unknown account: " + id,
						Map.of("accountId", id)));
	}

	private static Transaction transaction(Account account, TransactionType type, TransferCreateRequest request) {
		Transaction transaction = new Transaction();
		transaction.setAccount(account);
		transaction.setType(type);
		transaction.setDate(request.date());
		transaction.setDescription(request.description());
		transaction.setStatus(request.status());
		return transaction;
	}

	private static void checkEditable(Transfer transfer) {
		TransactionService.checkOpen(transfer.from().getAccount());
		TransactionService.checkOpen(transfer.to().getAccount());
		TransactionService.checkNotReconciled(transfer.from());
		TransactionService.checkNotReconciled(transfer.to());
	}

	private void setAmounts(Transfer transfer, BigDecimal fromAmount, BigDecimal toAmount, BigDecimal rate) {
		String fromCurrency = transfer.from().getAccount().getCurrency().getCode();
		String toCurrency = transfer.to().getAccount().getCurrency().getCode();
		if (fromCurrency.equals(toCurrency) && fromAmount.compareTo(toAmount) != 0) {
			throw new BusinessRuleException("transfer.amountsDiffer",
					"The amounts must be equal: both accounts are in " + fromCurrency,
					Map.of("currencyCode", fromCurrency));
		}
		if (rate != null && fromAmount.multiply(rate).subtract(toAmount).abs().compareTo(RATE_TOLERANCE) > 0) {
			throw new BusinessRuleException("transfer.rateMismatch", "The rate doesn't match the amounts", Map.of());
		}

		String baseCurrency = configurationService.baseCurrency().getCode();
		BigDecimal fromRate;
		BigDecimal toRate;
		if (fromCurrency.equals(baseCurrency)) {
			fromRate = BigDecimal.ONE.setScale(Decimals.MAX_RATE);
			toRate = storable(fromAmount.divide(toAmount, MathContext.DECIMAL128));
		} else if (toCurrency.equals(baseCurrency)) {
			fromRate = storable(toAmount.divide(fromAmount, MathContext.DECIMAL128));
			toRate = BigDecimal.ONE.setScale(Decimals.MAX_RATE);
		} else {
			// Neither amount gives a rate to the base currency, and the client isn't asked for one:
			// a transfer doesn't count as money in or out. 0 means "no rate".
			fromRate = NO_RATE;
			toRate = NO_RATE;
		}

		transfer.from().setAmount(fromAmount.setScale(Decimals.MAX_AMOUNT));
		transfer.from().setExchangeRate(fromRate);
		transfer.to().setAmount(toAmount.setScale(Decimals.MAX_AMOUNT));
		transfer.to().setExchangeRate(toRate);
	}

	/** A calculated rate with the column's scale; amounts too far apart give one that doesn't fit. */
	private static BigDecimal storable(BigDecimal rate) {
		BigDecimal rounded = rate.setScale(Decimals.MAX_RATE, RoundingMode.HALF_UP);
		if (rounded.signum() == 0 || rounded.compareTo(RATE_LIMIT) >= 0) {
			throw new BusinessRuleException("transfer.rateOutOfRange",
					"The amounts are too far apart to calculate an exchange rate", Map.of());
		}
		return rounded;
	}

	private TransferResponse toResponse(Transfer transfer) {
		BigDecimal rate = transfer.to().getAmount().divide(transfer.from().getAmount(), MathContext.DECIMAL128);
		return new TransferResponse(transactionService.toResponse(transfer.from()),
				transactionService.toResponse(transfer.to()), configurationService.decimals().roundRate(rate));
	}
}
