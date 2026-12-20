package com.shk.mybudget.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;

class TransactionRequestsTest {

	@Test
	void blankBankFieldsBecomeNull() {
		assertThat(create(" ")).extracting("bankReference", "bankDescription").containsOnlyNulls();
		assertThat(update("")).extracting("bankReference", "bankDescription").containsOnlyNulls();
	}

	@Test
	void bankFieldsWithTextAreKept() {
		assertThat(create("REF")).extracting("bankReference", "bankDescription").containsExactly("REF", "REF");
		assertThat(update("REF")).extracting("bankReference", "bankDescription").containsExactly("REF", "REF");
	}

	private static TransactionCreateRequest create(String bankText) {
		return new TransactionCreateRequest(1L, LocalDate.EPOCH, "Lunch", TransactionType.OUTFLOW, BigDecimal.ONE, null,
				null, TransactionStatus.PENDING, null, bankText, bankText);
	}

	private static TransactionUpdateRequest update(String bankText) {
		return new TransactionUpdateRequest(LocalDate.EPOCH, "Lunch", TransactionType.OUTFLOW, BigDecimal.ONE, null,
				null, null, bankText, bankText, 0L);
	}
}
