package com.shk.mybudget.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.shk.mybudget.entity.AccountType;

class AccountRequestsTest {

	@Test
	void blankBankBecomesNull() {
		assertThat(new AccountCreateRequest("Wallet", "USD", AccountType.CASH, "  ").bank()).isNull();
		assertThat(new AccountUpdateRequest("Wallet", AccountType.CASH, "", 0L).bank()).isNull();
	}

	@Test
	void bankWithTextIsKept() {
		assertThat(new AccountCreateRequest("Savings", "USD", AccountType.BANK, "Bank A").bank()).isEqualTo("Bank A");
		assertThat(new AccountUpdateRequest("Savings", AccountType.BANK, "Bank A", 0L).bank()).isEqualTo("Bank A");
	}
}
