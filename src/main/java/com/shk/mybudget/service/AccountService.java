package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.AccountMapper;
import com.shk.mybudget.repository.AccountBalance;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CurrencyRepository;

/**
 * The current user's accounts. Balances are derived from transactions on every read and
 * rounded only in the response, to the user's {@code amountDecimals}.
 */
@Service
@Transactional(readOnly = true)
public class AccountService {

	private static final Logger log = LoggerFactory.getLogger(AccountService.class);

	private final AccountRepository accountRepository;
	private final CurrencyRepository currencyRepository;
	private final AccountMapper accountMapper;
	private final ConfigurationService configurationService;
	private final CurrentUser currentUser;

	public AccountService(AccountRepository accountRepository, CurrencyRepository currencyRepository,
			AccountMapper accountMapper, ConfigurationService configurationService, CurrentUser currentUser) {
		this.accountRepository = accountRepository;
		this.currencyRepository = currencyRepository;
		this.accountMapper = accountMapper;
		this.configurationService = configurationService;
		this.currentUser = currentUser;
	}

	/**
	 * @param active optional filter: {@code null} returns open and closed accounts
	 * @param name   optional filter: part of the name, ignoring case and accents; blank = none
	 */
	public Page<AccountResponse> list(Boolean active, String name, boolean includeProjected, Pageable pageable) {
		String search = name == null || name.isBlank() ? null : name.strip();
		Page<Account> accounts = accountRepository.search(currentUser.id(), active, search, pageable);
		Map<Long, BigDecimal> balances = balances(accounts.getContent(), includeProjected);
		Decimals decimals = configurationService.decimals();
		return accounts.map(account -> toResponse(account, balances, decimals));
	}

	public AccountResponse get(Long id, boolean includeProjected) {
		Account account = find(id);
		return toResponse(account, balances(List.of(account), includeProjected), configurationService.decimals());
	}

	@Transactional
	public AccountResponse create(AccountCreateRequest request) {
		Currency currency = currencyRepository.findByCode(request.currencyCode())
				.orElseThrow(() -> new BusinessRuleException("currency.unknown",
						"Unknown currency: " + request.currencyCode(), Map.of("currencyCode", request.currencyCode())));
		Account account = accountMapper.toEntity(request);
		account.setUserId(currentUser.id());
		account.setCurrency(currency);
		account.setActive(true);
		Account saved = accountRepository.save(account);
		log.info("Account created: id={}", saved.getId());
		// A new account has no transactions yet.
		return toResponse(saved, Map.of(), configurationService.decimals());
	}

	@Transactional
	public AccountResponse update(Long id, AccountUpdateRequest request) {
		Account account = find(id);
		checkVersion(account, request.version());
		accountMapper.update(request, account);
		AccountResponse response = save(account);
		log.info("Account updated: id={}", id);
		return response;
	}

	@Transactional
	public AccountResponse changeActive(Long id, AccountActiveRequest request) {
		Account account = find(id);
		checkVersion(account, request.version());
		account.setActive(request.active());
		AccountResponse response = save(account);
		log.info("Account {}: id={}", request.active() ? "reopened" : "closed", id);
		return response;
	}

	private Account find(Long id) {
		return accountRepository.findByIdAndUserId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Account", id));
	}

	/** The client must send the version it loaded; otherwise someone changed it meanwhile. */
	private void checkVersion(Account account, long requestVersion) {
		if (account.getVersion() != requestVersion) {
			throw new ObjectOptimisticLockingFailureException(Account.class, account.getId());
		}
	}

	/** Flushes so the response carries the new version. */
	private AccountResponse save(Account account) {
		Account saved = accountRepository.saveAndFlush(account);
		return toResponse(saved, balances(List.of(saved), true), configurationService.decimals());
	}

	private Map<Long, BigDecimal> balances(List<Account> accounts, boolean includeProjected) {
		if (accounts.isEmpty()) {
			return Map.of();
		}
		List<Long> ids = accounts.stream().map(Account::getId).toList();
		return accountRepository.findBalances(ids, includeProjected).stream()
				.collect(Collectors.toMap(AccountBalance::getAccountId, AccountBalance::getBalance));
	}

	private AccountResponse toResponse(Account account, Map<Long, BigDecimal> balances, Decimals decimals) {
		BigDecimal balance = balances.getOrDefault(account.getId(), BigDecimal.ZERO);
		return accountMapper.toResponse(account, decimals.roundAmount(balance));
	}
}
