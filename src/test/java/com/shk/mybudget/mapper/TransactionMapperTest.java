package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.shk.mybudget.dto.request.TransactionCreateRequest;
import com.shk.mybudget.dto.request.TransactionUpdateRequest;
import com.shk.mybudget.dto.response.AccountSummaryResponse;
import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.dto.response.TransactionResponse;
import com.shk.mybudget.entity.Account;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;

class TransactionMapperTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);

	private final CurrencyMapper currencyMapper = mock(CurrencyMapper.class);
	private final TransactionMapper mapper = new TransactionMapperImpl(currencyMapper);

	@Test
	void toResponseMapsFieldsAndUsesTheGivenNumbers() {
		Currency currency = new Currency();
		CurrencyResponse currencyResponse = new CurrencyResponse("USD", "US dollar", "$");
		when(currencyMapper.toResponse(currency)).thenReturn(currencyResponse);
		Transaction transaction = stored(currency);

		TransactionResponse response = mapper.toResponse(transaction, new BigDecimal("1.1"), new BigDecimal("2.2"),
				new BigDecimal("3.3"));

		assertThat(response).isEqualTo(new TransactionResponse(7L, DATE,
				new AccountSummaryResponse(1L, "Wallet", currencyResponse), "Lunch", TransactionType.OUTFLOW,
				new BigDecimal("1.1"), new BigDecimal("2.2"), new BigDecimal("3.3"),
				new CategorySummaryResponse(5L, "Food"), TransactionStatus.PENDING, DATE, "REF", "Bank text", 8L, 4));
	}

	@Test
	void toEntityCopiesOnlyRequestFields() {
		Transaction transaction = mapper.toEntity(new TransactionCreateRequest(1L, DATE, "Lunch",
				TransactionType.INFLOW, BigDecimal.TEN, BigDecimal.TWO, 5L, TransactionStatus.PROJECTED, DATE, "REF",
				"Bank text"));

		assertThat(transaction.getDate()).isEqualTo(DATE);
		assertThat(transaction.getDescription()).isEqualTo("Lunch");
		assertThat(transaction.getType()).isEqualTo(TransactionType.INFLOW);
		assertThat(transaction.getAmount()).isEqualTo(BigDecimal.TEN);
		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PROJECTED);
		assertThat(transaction.getBankDate()).isEqualTo(DATE);
		assertThat(transaction.getBankReference()).isEqualTo("REF");
		assertThat(transaction.getBankDescription()).isEqualTo("Bank text");
		// Set by the service.
		assertThat(transaction).extracting("id", "account", "category", "exchangeRate", "idempotencyKey",
				"transferTransactionId")
				.containsOnlyNulls();
	}

	@Test
	void updateNeverCopiesVersionStatusOrRelations() {
		Transaction transaction = stored(new Currency());
		UUID key = UUID.randomUUID();
		transaction.setIdempotencyKey(key);
		Account account = transaction.getAccount();
		Category category = transaction.getCategory();

		mapper.update(new TransactionUpdateRequest(DATE.plusDays(1), "Dinner", TransactionType.INFLOW, BigDecimal.TEN,
				BigDecimal.TWO, 9L, null, null, null, 1L), transaction);

		assertThat(transaction.getDate()).isEqualTo(DATE.plusDays(1));
		assertThat(transaction.getDescription()).isEqualTo("Dinner");
		assertThat(transaction.getType()).isEqualTo(TransactionType.INFLOW);
		assertThat(transaction.getAmount()).isEqualTo(BigDecimal.TEN);
		assertThat(transaction).extracting("bankDate", "bankReference", "bankDescription").containsOnlyNulls();
		assertThat(transaction.getVersion()).isEqualTo(4);
		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PENDING);
		assertThat(transaction.getExchangeRate()).isEqualTo(BigDecimal.ONE);
		assertThat(transaction.getAccount()).isSameAs(account);
		assertThat(transaction.getCategory()).isSameAs(category);
		assertThat(transaction.getIdempotencyKey()).isEqualTo(key);
		assertThat(transaction.getTransferTransactionId()).isEqualTo(8L);
	}

	private static Transaction stored(Currency currency) {
		Account account = new Account();
		account.setId(1L);
		account.setName("Wallet");
		account.setCurrency(currency);
		Category category = new Category();
		category.setId(5L);
		category.setName("Food");
		Transaction transaction = new Transaction();
		transaction.setId(7L);
		transaction.setDate(DATE);
		transaction.setAccount(account);
		transaction.setCategory(category);
		transaction.setDescription("Lunch");
		transaction.setType(TransactionType.OUTFLOW);
		transaction.setAmount(BigDecimal.ONE);
		transaction.setExchangeRate(BigDecimal.ONE);
		transaction.setStatus(TransactionStatus.PENDING);
		transaction.setBankDate(DATE);
		transaction.setBankReference("REF");
		transaction.setBankDescription("Bank text");
		transaction.setTransferTransactionId(8L);
		transaction.setVersion(4);
		return transaction;
	}
}
