package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;

class CustomStatementReaderTest {

	private final CustomStatementReader reader = new CustomStatementReader();

	@Test
	void readsEveryColumn() {
		Statement statement = read("""
				date,description,type,amount,exchangeRate,category,bankReference,bankDescription
				2026-12-01,"Dinner, with tip",OUTFLOW,15270.08,510.25,Food > Out,123,SHOP SAN JOSE
				""");

		assertThat(statement.currencyCode()).isNull();
		assertThat(statement.rows()).containsExactly(new StatementRow(2, LocalDate.of(2026, 12, 1), "Dinner, with tip",
				TransactionType.OUTFLOW, new BigDecimal("15270.0800"), new BigDecimal("510.250000"), "Food > Out",
				"123", "SHOP SAN JOSE"));
	}

	@Test
	void acceptsSemicolonsAnyOrderAndEmptyLinesAndUsesTheDescriptionAsTheBanks() {
		Statement statement = read("Amount; TYPE ;date;description;;\r\n5;inflow;2026-12-01;Gift;;\r\n;;;;;\r\n");

		assertThat(statement.rows()).containsExactly(new StatementRow(2, LocalDate.of(2026, 12, 1), "Gift",
				TransactionType.INFLOW, new BigDecimal("5.0000"), null, null, null, "Gift"));
	}

	@Test
	void readsTheEncodingsOfExcel() {
		String text = "date,description,type,amount\n2026-12-01,Habitación,OUTFLOW,1";

		assertThat(reader.read(("\uFEFF" + text).getBytes(StandardCharsets.UTF_8)).rows().getFirst().description())
				.isEqualTo("Habitación");
		assertThat(reader.read(text.getBytes(Charset.forName("windows-1252"))).rows().getFirst().description())
				.isEqualTo("Habitación");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "date,description,amount\n2026-12-01,Gift,1", "date,date,description,type,amount\n" })
	void aFileWithoutTheColumnsIsInvalid(String text) {
		assertThatThrownBy(() -> read(text)).isInstanceOfSatisfying(BusinessRuleException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("import.invalidFile"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"date          | 01/12/2026,Gift,INFLOW,1,,",
			"date          | ,Gift,INFLOW,1,,",
			"description   | 2026-12-01,,INFLOW,1,,",
			"type          | 2026-12-01,Gift,CREDIT,1,,",
			"amount        | 2026-12-01,Gift,INFLOW,-1,,",
			"amount        | 2026-12-01,Gift,INFLOW,0,,",
			"amount        | 2026-12-01,Gift,INFLOW,1.23456,,",
			"amount        | '2026-12-01,Gift,INFLOW,\"1,500\",,'",
			"type          | 2026-12-01,Gift",
			"exchangeRate  | 2026-12-01,Gift,INFLOW,1,x," })
	void aWrongValueIsAnErrorWithItsLineAndColumn(String column, String line) {
		assertInvalidRow(column, line);
	}

	@Test
	void textsHaveTheSameLimitsAsATransaction() {
		assertInvalidRow("description", "2026-12-01," + "x".repeat(256) + ",INFLOW,1,,");
		assertInvalidRow("bankReference", "2026-12-01,Gift,INFLOW,1,," + "x".repeat(121));
	}

	private void assertInvalidRow(String column, String line) {
		assertThatThrownBy(() -> read("date,description,type,amount,exchangeRate,bankReference\n"
				+ "2026-12-01,Ok,INFLOW,1,,\n" + line + "\n"))
				.isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("import.invalidRow");
					assertThat(ex.getArgs()).isEqualTo(Map.of("line", 3, "column", column));
				});
	}

	private Statement read(String text) {
		return reader.read(text.getBytes(StandardCharsets.UTF_8));
	}
}
