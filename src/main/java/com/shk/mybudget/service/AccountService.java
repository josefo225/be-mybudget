package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountGroupBy;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountGroupResponse;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.CurrencyRateResponse;
import com.shk.mybudget.dto.response.GroupedAccountResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.AccountMapper;
import com.shk.mybudget.repository.AccountBalance;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CurrencyRate;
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

	/**
	 * All the user's accounts in groups, for the home page (not paged: a user's accounts are few).
	 * Balances stay in each account's currency; only the base amounts are converted, with the
	 * newest rate the user recorded for each currency (a condensed view, not an exact value).
	 * Groups are sorted by bank or currency code; the accounts without a bank come last.
	 *
	 * @param active optional filter: {@code null} returns open and closed accounts
	 */
	public List<AccountGroupResponse> groups(AccountGroupBy by, Boolean active, boolean includeProjected) {
		List<Account> accounts = accountRepository
				.search(currentUser.id(), active, null, Pageable.unpaged(Sort.by("name"))).getContent();
		if (accounts.isEmpty()) {
			return List.of();
		}
		Map<Long, BigDecimal> balances = balances(accounts, includeProjected);
		Long baseCurrencyId = configurationService.baseCurrency().getId();
		Map<Long, BigDecimal> rates = accountRepository.findLatestRates(currentUser.id()).stream()
				.collect(Collectors.toMap(CurrencyRate::getCurrencyId, CurrencyRate::getRate));
		rates.put(baseCurrencyId, BigDecimal.ONE);

		// A TreeMap accepts the null bank and sorts it last.
		Map<String, List<Account>> groups = new TreeMap<>(
				Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())));
		for (Account account : accounts) {
			String key = by == AccountGroupBy.BANK ? account.getBank() : account.getCurrency().getCode();
			groups.computeIfAbsent(key, k -> new ArrayList<>()).add(account);
		}
		Decimals decimals = configurationService.decimals();
		return groups.entrySet().stream()
				.map(group -> toGroup(by, group.getKey(), group.getValue(), balances, rates, baseCurrencyId, decimals))
				.toList();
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

	/**
	 * One group: rounds only at the end, so the totals add up the exact balances. An account whose
	 * currency has no rate has no base balance (a zero balance needs no rate).
	 */
	private AccountGroupResponse toGroup(AccountGroupBy by, String key, List<Account> accounts,
			Map<Long, BigDecimal> balances, Map<Long, BigDecimal> rates, Long baseCurrencyId, Decimals decimals) {
		BigDecimal total = BigDecimal.ZERO;
		BigDecimal baseTotal = null;
		boolean incomplete = false;
		Map<String, BigDecimal> ratesUsed = new TreeMap<>();
		List<GroupedAccountResponse> responses = new ArrayList<>();
		for (Account account : accounts) {
			Currency currency = account.getCurrency();
			BigDecimal balance = balances.getOrDefault(account.getId(), BigDecimal.ZERO);
			BigDecimal rate = rates.get(currency.getId());
			BigDecimal baseBalance;
			if (balance.signum() == 0) {
				baseBalance = BigDecimal.ZERO;
			} else if (rate == null) {
				baseBalance = null;
			} else {
				baseBalance = balance.multiply(rate);
			}
			if (rate != null && !currency.getId().equals(baseCurrencyId)) {
				ratesUsed.put(currency.getCode(), decimals.roundRate(rate));
			}
			total = total.add(balance);
			if (baseBalance == null) {
				incomplete = true;
			} else {
				baseTotal = baseTotal == null ? baseBalance : baseTotal.add(baseBalance);
			}
			responses.add(accountMapper.toGroupedResponse(account, decimals.roundAmount(balance),
					baseBalance == null ? null : decimals.roundAmount(baseBalance)));
		}
		List<CurrencyRateResponse> rateResponses = ratesUsed.entrySet().stream()
				.map(entry -> new CurrencyRateResponse(entry.getKey(), entry.getValue())).toList();
		return by == AccountGroupBy.BANK
				? new AccountGroupResponse(key, null, null, round(baseTotal, decimals), incomplete, rateResponses,
						responses)
				: new AccountGroupResponse(null, responses.getFirst().currency(), decimals.roundAmount(total),
						round(baseTotal, decimals), incomplete, rateResponses, responses);
	}

	private static BigDecimal round(BigDecimal value, Decimals decimals) {
		return value == null ? null : decimals.roundAmount(value);
	}

	private AccountResponse toResponse(Account account, Map<Long, BigDecimal> balances, Decimals decimals) {
		BigDecimal balance = balances.getOrDefault(account.getId(), BigDecimal.ZERO);
		return accountMapper.toResponse(account, decimals.roundAmount(balance));
	}
}
