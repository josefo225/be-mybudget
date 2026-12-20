package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.AccountActiveRequest;
import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.AccountType;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.AccountMapper;
import com.shk.mybudget.repository.AccountBalance;
import com.shk.mybudget.repository.AccountRepository;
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
