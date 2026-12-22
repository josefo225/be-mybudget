package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.shk.mybudget.dto.request.RecurringTransactionCreateRequest;
import com.shk.mybudget.dto.request.RecurringTransactionUpdateRequest;
import com.shk.mybudget.dto.response.AccountSummaryResponse;
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.RecurringTransactionResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.RecurrenceFrequency;
import com.shk.mybudget.entity.RecurringTransaction;
import com.shk.mybudget.entity.TransactionType;

class RecurringTransactionMapperTest {

	private static final LocalDate START = LocalDate.of(2026, 1, 15);
	private static final LocalDate END = LocalDate.of(2026, 12, 15);
	private static final LocalDate NEXT = LocalDate.of(2026, 3, 15);

	private final CurrencyMapper currencyMapper = mock(CurrencyMapper.class);
	private final RecurringTransactionMapper mapper = new RecurringTransactionMapperImpl(currencyMapper);

	@Test
	void toResponseMapsFieldsAndUsesTheGivenAmountAndNextDate() {
		RecurringTransaction rule = stored();
		CurrencyResponse currency = new CurrencyResponse("USD", "US dollar", "$");
		when(currencyMapper.toResponse(rule.getAccount().getCurrency())).thenReturn(currency);

		assertThat(mapper.toResponse(rule, BigDecimal.TWO, null)).isEqualTo(new RecurringTransactionResponse(7L,
				new AccountSummaryResponse(1L, "Bank", currency), "Rent", TransactionType.OUTFLOW, BigDecimal.TWO,
				new CategorySummaryResponse(5L, "Home"), RecurrenceFrequency.MONTHLY, START, END, null, false, 4));
		assertThat(mapper.toResponse(rule, BigDecimal.TWO, END).nextDate()).isEqualTo(END);
	}

	@Test
	void toEntityCopiesOnlyRequestFields() {
		RecurringTransaction rule = mapper.toEntity(new RecurringTransactionCreateRequest(1L, "Rent",
				TransactionType.OUTFLOW, BigDecimal.TEN, 5L, RecurrenceFrequency.WEEKLY, START, END));

		assertThat(rule).extracting("description", "type", "amount", "frequency", "startDate", "endDate")
				.containsExactly("Rent", TransactionType.OUTFLOW, BigDecimal.TEN, RecurrenceFrequency.WEEKLY, START,
						END);
		// Set by the service.
		assertThat(rule).extracting("id", "account", "category", "nextDate").containsOnlyNulls();
	}

	@Test
	void updateNeverCopiesVersionNextDateOrRelations() {
		RecurringTransaction rule = stored();
		Account account = rule.getAccount();
		Category category = rule.getCategory();

		mapper.update(new RecurringTransactionUpdateRequest("Salary", TransactionType.INFLOW, BigDecimal.TEN, 9L,
				RecurrenceFrequency.YEARLY, START.plusDays(1), null, 1L), rule);

		assertThat(rule).extracting("description", "type", "amount", "frequency", "startDate", "endDate")
				.containsExactly("Salary", TransactionType.INFLOW, BigDecimal.TEN, RecurrenceFrequency.YEARLY,
						START.plusDays(1), null);
		assertThat(rule.getId()).isEqualTo(7L);
		assertThat(rule.getAccount()).isSameAs(account);
		assertThat(rule.getCategory()).isSameAs(category);
		assertThat(rule.getNextDate()).isEqualTo(NEXT);
		assertThat(rule.isActive()).isFalse();
		assertThat(rule.getVersion()).isEqualTo(4);
	}

	private static RecurringTransaction stored() {
		Account account = new Account();
		account.setId(1L);
		account.setName("Bank");
		account.setCurrency(new Currency());
		Category category = new Category();
		category.setId(5L);
		category.setName("Home");
		RecurringTransaction rule = new RecurringTransaction();
		rule.setId(7L);
		rule.setAccount(account);
		rule.setCategory(category);
		rule.setDescription("Rent");
		rule.setType(TransactionType.OUTFLOW);
		rule.setAmount(BigDecimal.ONE);
		rule.setFrequency(RecurrenceFrequency.MONTHLY);
		rule.setStartDate(START);
		rule.setEndDate(END);
		rule.setNextDate(NEXT);
		rule.setActive(false);
		rule.setVersion(4);
		return rule;
	}
}
