package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.junit.jupiter.api.Test;

import com.shk.mybudget.entity.TransactionType;
import com.shk.mybudget.exception.BusinessRuleException;

/** The files have the layout of a real statement, with invented data. */
class BacStatementReaderTest {

	private static final Object[] ACCOUNT = { "Producto", "CR00000000000000000000", null, null, null, "CRC" };
	private static final Object[] HEADER = { "Fecha", "Referencia", null, "Código", "Descripción", null, null,
			"Débitos", "Créditos", "Balance*" };

	private final BacStatementReader reader = new BacStatementReader();

	@Test
	void readsOnlyTheMovements() throws IOException {
		Statement statement = reader.read(file(
				new Object[] { null, null, null, null, "DETALLE DE MOVIMIENTOS DEL PERÍODO" },
				ACCOUNT,
				new Object[] { "Fecha", 46377.95 },
				HEADER,
				new Object[] { null, null, null, null, "Saldo Inicial", null, null, null, null, "1000.00" },
				movement("01/12/2026", "123", "SHOP\\        SAN JOSE", 15270.08, 0),
				movement("31/12/2026", "", "SALARY", 0, 500000),
				new Object[] { "AT", "Transacción Cajeros Automáticos", null, null, null, null, null, "2", 280000 },
				new Object[] { "Totales", null, null, null, null, null, null, "82", "3429155.76" }));

		assertThat(statement.currencyCode()).isEqualTo("CRC");
		assertThat(statement.rows()).containsExactly(
				new StatementRow(6, LocalDate.of(2026, 12, 1), "SHOP\\ SAN JOSE", TransactionType.OUTFLOW,
						new BigDecimal("15270.0800"), null, null, "123", "SHOP\\ SAN JOSE"),
				new StatementRow(7, LocalDate.of(2026, 12, 31), "SALARY", TransactionType.INFLOW,
						new BigDecimal("500000.0000"), null, null, null, "SALARY"));
	}

	@Test
	void findsTheColumnsByTheirTitlesAndSkipsMovementsOfZero() throws IOException {
		Statement statement = reader.read(file(
				new Object[] { "Descripción", "Créditos", "Débitos", "Referencia", "Fecha" },
				new Object[] { "FREE", 0, 0, "1", "01/12/2026" },
				new Object[] { "TIP", 20, null, "2", "02/12/2026" }));

		assertThat(statement.currencyCode()).isNull();
		assertThat(statement.rows()).singleElement()
				.satisfies(row -> assertThat(row.amount()).isEqualTo(new BigDecimal("20.0000")));
	}

	@Test
	void anotherKindOfFileIsInvalid() throws IOException {
		byte[] withoutHeader = file(ACCOUNT, movement("01/12/2026", "1", "SHOP", 1, 0));

		for (byte[] file : new byte[][] { withoutHeader, new byte[0], "a,b".getBytes(StandardCharsets.UTF_8) }) {
			assertThatThrownBy(() -> reader.read(file)).isInstanceOfSatisfying(BusinessRuleException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("import.invalidFile"));
		}
	}

	@Test
	void aDamagedMovementIsAnErrorWithItsLine() throws IOException {
		assertInvalidRow("Fecha", movement("31/02/2026", "1", "SHOP", 1, 0));
		assertInvalidRow("Descripción", movement("01/12/2026", "1", " ", 1, 0));
		assertInvalidRow("Débitos", movement("01/12/2026", "1", "SHOP", "1,5", 0));
		assertInvalidRow("Débitos", movement("01/12/2026", "1", "SHOP", 1, 2));
	}

	private void assertInvalidRow(String column, Object[] movement) throws IOException {
		byte[] file = file(HEADER, movement);
		assertThatThrownBy(() -> reader.read(file)).isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo("import.invalidRow");
			assertThat(ex.getArgs()).isEqualTo(Map.of("line", 2, "column", column));
		});
	}

	private static Object[] movement(String date, String reference, String description, Object debit, Object credit) {
		return new Object[] { date, reference, null, "CP", description, null, null, debit, credit, 0 };
	}

	private static byte[] file(Object[]... rows) throws IOException {
		try (HSSFWorkbook workbook = new HSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			Sheet sheet = workbook.createSheet("Report1");
			for (int i = 0; i < rows.length; i++) {
				Row row = sheet.createRow(i);
				for (int j = 0; j < rows[i].length; j++) {
					if (rows[i][j] == null) {
						continue;
					}
					Cell cell = row.createCell(j);
					if (rows[i][j] instanceof Number number) {
						cell.setCellValue(number.doubleValue());
					} else {
						cell.setCellValue((String) rows[i][j]);
					}
				}
			}
			workbook.write(output);
			return output.toByteArray();
		}
	}
}
