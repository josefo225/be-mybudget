package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.shk.mybudget.dto.response.CategorySummaryResponse;
import com.shk.mybudget.dto.response.ImportMatchResponse;
import com.shk.mybudget.dto.response.ImportRowResponse;
import com.shk.mybudget.dto.response.ImportRowStatus;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.service.StatementRow;

class ImportMapperTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 20);

	private final ImportMapper mapper = Mappers.getMapper(ImportMapper.class);

	@Test
	void toMatchMapsTheTransaction() {
		Transaction transaction = new Transaction();
		transaction.setId(7L);
		transaction.setDate(DATE);
		transaction.setDescription("Lunch");
		transaction.setCategory(category());
		transaction.setStatus(TransactionStatus.PENDING);
		transaction.setTransferTransactionId(8L);

		assertThat(mapper.toMatch(transaction)).isEqualTo(new ImportMatchResponse(7L, DATE, "Lunch",
				new CategorySummaryResponse(5L, "Food"), TransactionStatus.PENDING, 8L));
	}

	@Test
	void toRowMapsTheRowAndTheGivenValues() {
		StatementRow row = new StatementRow(3, DATE, "Lunch", TransactionType.OUTFLOW, BigDecimal.TEN, BigDecimal.TWO,
				"Food", "REF", "SHOP");
		List<ImportMatchResponse> matches = List.of(new ImportMatchResponse(7L, DATE, "Lunch", null,
				TransactionStatus.PENDING, null));

		assertThat(mapper.toRow(row, category(), ImportRowStatus.MATCHED, 7L, matches)).isEqualTo(new ImportRowResponse(
				ImportRowStatus.MATCHED, DATE, "Lunch", TransactionType.OUTFLOW, BigDecimal.TEN, BigDecimal.TWO,
				new CategorySummaryResponse(5L, "Food"), "REF", "SHOP", 7L, matches));
		assertThat(mapper.toRow(row, null, ImportRowStatus.NEW, null, List.of()).category()).isNull();
	}

	private static Category category() {
		Category category = new Category();
		category.setId(5L);
		category.setName("Food");
		category.setDescription("Not the row's");
		return category;
	}
}
