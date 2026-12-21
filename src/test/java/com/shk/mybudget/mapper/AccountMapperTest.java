package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.shk.mybudget.dto.request.AccountCreateRequest;
import com.shk.mybudget.dto.request.AccountUpdateRequest;
import com.shk.mybudget.dto.response.AccountResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.GroupedAccountResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.AccountType;
import com.shk.mybudget.entity.Currency;

class AccountMapperTest {

	private final CurrencyMapper currencyMapper = mock(CurrencyMapper.class);
	private final AccountMapper mapper = new AccountMapperImpl(currencyMapper);

	@Test
	void toResponseMapsFieldsCurrencyAndBalance() {
		Currency currency = new Currency();
		CurrencyResponse currencyResponse = new CurrencyResponse("CRC", "Costa Rican colón", "₡");
		when(currencyMapper.toResponse(currency)).thenReturn(currencyResponse);
		Account account = new Account();
		account.setId(5L);
		account.setName("Savings");
		account.setCurrency(currency);
		account.setAccountType(AccountType.BANK);
		account.setBank("Bank A");
		account.setActive(true);
		account.setVersion(2);

		AccountResponse response = mapper.toResponse(account, new BigDecimal("10.5"));

		assertThat(response).isEqualTo(new AccountResponse(5L, "Savings", currencyResponse, AccountType.BANK, "Bank A",
				true, 2, new BigDecimal("10.5")));
	}

	@Test
	void toGroupedResponseMapsFieldsCurrencyAndBothBalances() {
		Currency currency = new Currency();
		CurrencyResponse currencyResponse = new CurrencyResponse("USD", "US dollar", "$");
		when(currencyMapper.toResponse(currency)).thenReturn(currencyResponse);
		Account account = new Account();
		account.setId(5L);
		account.setName("Visa");
		account.setCurrency(currency);
		account.setAccountType(AccountType.CREDIT_CARD);
		account.setBank("Bank A");
		account.setActive(true);
		account.setVersion(2);

		GroupedAccountResponse response = mapper.toGroupedResponse(account, new BigDecimal("-10.5"),
				new BigDecimal("-5000"));

		assertThat(response).isEqualTo(new GroupedAccountResponse(5L, "Visa", currencyResponse,
				AccountType.CREDIT_CARD, "Bank A", true, 2, new BigDecimal("-10.5"), new BigDecimal("-5000")));
	}

	@Test
	void toEntityCopiesOnlyRequestFields() {
		Account account = mapper.toEntity(new AccountCreateRequest("Card", "USD", AccountType.CREDIT_CARD, "Bank B"));

		assertThat(account.getName()).isEqualTo("Card");
		assertThat(account.getAccountType()).isEqualTo(AccountType.CREDIT_CARD);
		assertThat(account.getBank()).isEqualTo("Bank B");
		assertThat(account.getId()).isNull();
		assertThat(account.getUserId()).isNull();
		assertThat(account.getCurrency()).isNull();
	}

	@Test
	void updateCopiesFieldsButNeverVersionUserOrCurrency() {
		UUID userId = UUID.randomUUID();
		Currency currency = new Currency();
		Account account = new Account();
		account.setUserId(userId);
		account.setCurrency(currency);
		account.setVersion(7);
		account.setBank("Old bank");

		mapper.update(new AccountUpdateRequest("Renamed", AccountType.CASH, null, 1L), account);

		assertThat(account.getName()).isEqualTo("Renamed");
		assertThat(account.getAccountType()).isEqualTo(AccountType.CASH);
		assertThat(account.getBank()).isNull();
		assertThat(account.getVersion()).isEqualTo(7);
		assertThat(account.getUserId()).isEqualTo(userId);
		assertThat(account.getCurrency()).isSameAs(currency);
	}
}
