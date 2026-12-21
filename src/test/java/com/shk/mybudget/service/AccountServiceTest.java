package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountGroupBy;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountGroupResponse;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.CurrencyRateResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.GroupedAccountResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.AccountType;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.AccountMapper;
import com.shk.mybudget.repository.AccountBalance;
import com.shk.mybudget.repository.AccountRepository;
import com.shk.mybudget.repository.CurrencyRate;
import com.shk.mybudget.repository.CurrencyRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final Pageable PAGEABLE = PageRequest.of(0, 20);
	private static final BigDecimal ZERO_BALANCE = new BigDecimal("0.00");

	@Mock
	private AccountRepository accountRepository;
	@Mock
	private CurrencyRepository currencyRepository;
	@Mock
	private AccountMapper accountMapper;
	@Mock
	private ConfigurationService configurationService;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private AccountService service;

	@BeforeEach
	void setUp() {
		// Not every test reaches these.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
		lenient().when(configurationService.decimals()).thenReturn(new Decimals(2, 6));
	}

	@Test
	void listWithoutFilterReturnsAllAccountsWithRoundedBalancesAndZeroWhenNoTransactions() {
		Account withTransactions = account(1L, 0);
		Account withoutTransactions = account(2L, 0);
		when(accountRepository.search(USER_ID, null, null, PAGEABLE))
				.thenReturn(new PageImpl<>(List.of(withTransactions, withoutTransactions)));
		when(accountRepository.findBalances(List.of(1L, 2L), true)).thenReturn(List.of(balance(1L, "150.5050")));
		AccountResponse first = response(1L);
		AccountResponse second = response(2L);
		when(accountMapper.toResponse(withTransactions, new BigDecimal("150.51"))).thenReturn(first);
		when(accountMapper.toResponse(withoutTransactions, ZERO_BALANCE)).thenReturn(second);

		Page<AccountResponse> result = service.list(null, null, true, PAGEABLE);

		assertThat(result.getContent()).containsExactly(first, second);
	}

	@Test
	void listWithFiltersAndWithoutProjectedPassesTrimmedName() {
		Account account = account(1L, 0);
		when(accountRepository.search(USER_ID, false, "sav", PAGEABLE))
				.thenReturn(new PageImpl<>(List.of(account)));
		when(accountRepository.findBalances(List.of(1L), false)).thenReturn(List.of());
		AccountResponse response = response(1L);
		when(accountMapper.toResponse(account, ZERO_BALANCE)).thenReturn(response);

		Page<AccountResponse> result = service.list(false, "  sav ", false, PAGEABLE);

		assertThat(result.getContent()).containsExactly(response);
	}

	@Test
	void listWithBlankNameDoesNotFilterByName() {
		when(accountRepository.search(USER_ID, null, null, PAGEABLE)).thenReturn(Page.empty());

		assertThat(service.list(null, "  ", true, PAGEABLE).getContent()).isEmpty();
	}

	@Test
	void listWithNoAccountsSkipsBalanceQuery() {
		when(accountRepository.search(USER_ID, null, null, PAGEABLE)).thenReturn(Page.empty());

		Page<AccountResponse> result = service.list(null, null, true, PAGEABLE);

		assertThat(result.getContent()).isEmpty();
		verify(accountRepository, never()).findBalances(anyCollection(), anyBoolean());
	}

	@Test
	void getReturnsAccountWithBalance() {
		Account account = account(1L, 0);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		when(accountRepository.findBalances(List.of(1L), false)).thenReturn(List.of(balance(1L, "-20.0000")));
		AccountResponse response = response(1L);
		when(accountMapper.toResponse(account, new BigDecimal("-20.00"))).thenReturn(response);

		assertThat(service.get(1L, false)).isEqualTo(response);
	}

	@Test
	void getUnknownOrOtherUsersAccountThrowsNotFound() {
		when(accountRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(9L, true)).isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void createSetsUserCurrencyAndActive() {
		AccountCreateRequest request = new AccountCreateRequest("Wallet", "USD", AccountType.CASH, null);
		Currency usd = new Currency();
		when(currencyRepository.findByCode("USD")).thenReturn(Optional.of(usd));
		Account account = account(1L, 0);
		account.setActive(false);
		when(accountMapper.toEntity(request)).thenReturn(account);
		when(accountRepository.save(account)).thenReturn(account);
		AccountResponse response = response(1L);
		when(accountMapper.toResponse(account, ZERO_BALANCE)).thenReturn(response);

		assertThat(service.create(request)).isEqualTo(response);
		assertThat(account.getUserId()).isEqualTo(USER_ID);
		assertThat(account.getCurrency()).isSameAs(usd);
		assertThat(account.isActive()).isTrue();
	}

	@Test
	void createWithUnknownCurrencyThrowsBusinessRule() {
		AccountCreateRequest request = new AccountCreateRequest("Wallet", "XXX", AccountType.CASH, null);
		when(currencyRepository.findByCode("XXX")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.create(request))
				.isInstanceOf(BusinessRuleException.class)
				.hasMessage("Unknown currency: XXX")
				.extracting("code", "args")
				.containsExactly("currency.unknown", Map.of("currencyCode", "XXX"));
		verify(accountRepository, never()).save(any());
	}

	@Test
	void updateCopiesFieldsAndFlushes() {
		Account account = account(1L, 3);
		AccountUpdateRequest request = new AccountUpdateRequest("Main", AccountType.BANK, "Bank A", 3L);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		when(accountRepository.saveAndFlush(account)).thenReturn(account);
		when(accountRepository.findBalances(List.of(1L), true)).thenReturn(List.of());
		AccountResponse response = response(1L);
		when(accountMapper.toResponse(account, ZERO_BALANCE)).thenReturn(response);

		assertThat(service.update(1L, request)).isEqualTo(response);
		verify(accountMapper).update(request, account);
	}

	@Test
	void updateWithStaleVersionThrowsConflict() {
		Account account = account(1L, 4);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));

		assertThatThrownBy(() -> service.update(1L, new AccountUpdateRequest("Main", AccountType.BANK, null, 3L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@Test
	void changeActiveClosesAccount() {
		Account account = account(1L, 2);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));
		when(accountRepository.saveAndFlush(account)).thenReturn(account);
		when(accountRepository.findBalances(List.of(1L), true)).thenReturn(List.of());
		AccountResponse response = response(1L);
		when(accountMapper.toResponse(account, ZERO_BALANCE)).thenReturn(response);

		assertThat(service.changeActive(1L, new AccountActiveRequest(false, 2L))).isEqualTo(response);
		assertThat(account.isActive()).isFalse();
	}

	@Test
	void changeActiveWithStaleVersionThrowsConflict() {
		Account account = account(1L, 2);
		when(accountRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(account));

		assertThatThrownBy(() -> service.changeActive(1L, new AccountActiveRequest(false, 1L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		assertThat(account.isActive()).isTrue();
	}

	// --- groups ---

	@Test
	void groupsByBankConvertWithTheLatestRateOfEachCurrencyAndPutNoBankLast() {
		givenGroupData();

		List<AccountGroupResponse> groups = service.groups(AccountGroupBy.BANK, null, true);

		assertThat(groups).extracting(AccountGroupResponse::bank).containsExactly("BAC", "BCR", null);
		assertThat(groups).extracting(AccountGroupResponse::currency, AccountGroupResponse::total)
				.containsOnly(tuple(null, null));

		AccountGroupResponse bac = groups.get(0);
		assertThat(bac.baseTotal()).isEqualTo(new BigDecimal("1071157.38"));
		assertThat(bac.baseTotalIncomplete()).isFalse();
		assertThat(bac.rates()).containsExactly(new CurrencyRateResponse("USD", new BigDecimal("510.250000")));
		assertThat(bac.accounts()).extracting(GroupedAccountResponse::name, GroupedAccountResponse::balance,
				GroupedAccountResponse::baseBalance).containsExactly(
						tuple("Checking", new BigDecimal("1250000.00"), new BigDecimal("1250000.00")),
						tuple("Visa", new BigDecimal("-350.50"), new BigDecimal("-178842.63")));

		// GBP has no rate: left out of the total, which is marked incomplete.
		AccountGroupResponse bcr = groups.get(1);
		assertThat(bcr.baseTotal()).isEqualTo(new BigDecimal("672000.00"));
		assertThat(bcr.baseTotalIncomplete()).isTrue();
		assertThat(bcr.rates()).containsExactly(new CurrencyRateResponse("EUR", new BigDecimal("560.000000")));
		assertThat(bcr.accounts()).extracting(GroupedAccountResponse::baseBalance)
				.containsExactly(new BigDecimal("672000.00"), null);

		// A zero balance needs no rate.
		AccountGroupResponse noBank = groups.get(2);
		assertThat(noBank.baseTotal()).isEqualTo(new BigDecimal("45000.00"));
		assertThat(noBank.baseTotalIncomplete()).isFalse();
		assertThat(noBank.rates()).isEmpty();
		assertThat(noBank.accounts()).extracting(GroupedAccountResponse::baseBalance)
				.containsExactly(new BigDecimal("0.00"), new BigDecimal("45000.00"));
	}

	@Test
	void groupsByCurrencyAddThePlainTotalAndTheBaseTotal() {
		givenGroupData();

		List<AccountGroupResponse> groups = service.groups(AccountGroupBy.CURRENCY, null, true);

		assertThat(groups).extracting(group -> group.currency().code()).containsExactly("CRC", "EUR", "GBP", "USD");
		assertThat(groups).extracting(AccountGroupResponse::bank).containsOnly((String) null);
		assertThat(groups).extracting(AccountGroupResponse::total, AccountGroupResponse::baseTotal,
				AccountGroupResponse::baseTotalIncomplete).containsExactly(
						tuple(new BigDecimal("1295000.00"), new BigDecimal("1295000.00"), false),
						tuple(new BigDecimal("1200.00"), new BigDecimal("672000.00"), false),
						tuple(new BigDecimal("300.00"), new BigDecimal("0.00"), true),
						tuple(new BigDecimal("-350.50"), new BigDecimal("-178842.63"), false));
		assertThat(groups.get(0).rates()).isEmpty();
		assertThat(groups.get(2).rates()).isEmpty();
		assertThat(groups.get(3).rates()).containsExactly(new CurrencyRateResponse("USD", new BigDecimal("510.250000")));
	}

	@Test
	void groupsWithoutAnyRateHaveNoBaseTotal() {
		Currency gbp = currency(4L, "GBP");
		Account pounds = account(4L, "Pounds", gbp, "BCR");
		givenAccounts(false, List.of(pounds));
		when(accountRepository.findBalances(List.of(4L), false)).thenReturn(List.of(balance(4L, "300")));
		when(configurationService.baseCurrency()).thenReturn(currency(1L, "CRC"));
		when(accountRepository.findLatestRates(USER_ID)).thenReturn(List.of());

		List<AccountGroupResponse> groups = service.groups(AccountGroupBy.BANK, false, false);

		assertThat(groups).singleElement().satisfies(group -> {
			assertThat(group.baseTotal()).isNull();
			assertThat(group.baseTotalIncomplete()).isTrue();
		});
	}

	@Test
	void groupsWithNoAccountsSkipTheOtherQueries() {
		givenAccounts(null, List.of());

		assertThat(service.groups(AccountGroupBy.BANK, null, true)).isEmpty();
		verify(accountRepository, never()).findBalances(anyCollection(), anyBoolean());
		verify(accountRepository, never()).findLatestRates(any());
	}

	/**
	 * Base currency CRC; latest rates: USD 510.25 and EUR 560, none for GBP. Banks BAC (CRC and
	 * USD), BCR (EUR and GBP) and no bank (CRC, and GBP with a zero balance).
	 */
	private void givenGroupData() {
		Currency crc = currency(1L, "CRC");
		Currency usd = currency(2L, "USD");
		Currency eur = currency(3L, "EUR");
		Currency gbp = currency(4L, "GBP");
		List<Account> accounts = List.of(account(1L, "Checking", crc, "BAC"), account(6L, "Empty", gbp, null),
				account(3L, "Euro savings", eur, "BCR"), account(4L, "Pounds", gbp, "BCR"),
				account(2L, "Visa", usd, "BAC"), account(5L, "Wallet", crc, null));
		givenAccounts(null, accounts);
		when(accountRepository.findBalances(List.of(1L, 6L, 3L, 4L, 2L, 5L), true)).thenReturn(List.of(
				balance(1L, "1250000"), balance(2L, "-350.5"), balance(3L, "1200"), balance(4L, "300"),
				balance(5L, "45000")));
		when(configurationService.baseCurrency()).thenReturn(crc);
		when(accountRepository.findLatestRates(USER_ID))
				.thenReturn(List.of(rate(1L, "1.000000"), rate(2L, "510.250000"), rate(3L, "560.000000")));
	}

	private void givenAccounts(Boolean active, List<Account> accounts) {
		when(accountRepository.search(eq(USER_ID), eq(active), isNull(),
				argThat(pageable -> pageable.isUnpaged() && pageable.getSort().equals(Sort.by("name")))))
				.thenReturn(new PageImpl<>(accounts));
		lenient().when(accountMapper.toGroupedResponse(any(), any(), any())).thenAnswer(invocation -> {
			Account account = invocation.getArgument(0);
			return new GroupedAccountResponse(account.getId(), account.getName(),
					new CurrencyResponse(account.getCurrency().getCode(), null, null), AccountType.BANK,
					account.getBank(), true, 0, invocation.getArgument(1), invocation.getArgument(2));
		});
	}

	private static Account account(Long id, String name, Currency currency, String bank) {
		Account account = account(id, 0);
		account.setName(name);
		account.setCurrency(currency);
		account.setBank(bank);
		return account;
	}

	private static Currency currency(Long id, String code) {
		Currency currency = new Currency();
		currency.setId(id);
		currency.setCode(code);
		return currency;
	}

	private static CurrencyRate rate(Long currencyId, String rate) {
		return new CurrencyRate() {
			@Override
			public Long getCurrencyId() {
				return currencyId;
			}

			@Override
			public BigDecimal getRate() {
				return new BigDecimal(rate);
			}
		};
	}

	private static Account account(Long id, long version) {
		Account account = new Account();
		account.setId(id);
		account.setVersion(version);
		return account;
	}

	private static AccountResponse response(Long id) {
		return new AccountResponse(id, "name", new CurrencyResponse("USD", "US dollar", "$"), AccountType.BANK,
				null, true, 0, BigDecimal.ZERO);
	}

	private static AccountBalance balance(Long accountId, String amount) {
		return new AccountBalance() {
			@Override
			public Long getAccountId() {
				return accountId;
			}

			@Override
			public BigDecimal getBalance() {
				return new BigDecimal(amount);
			}
		};
	}
}
