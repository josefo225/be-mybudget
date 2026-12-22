package com.shk.mybudget.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Component;

import com.shk.mybudget.entity.TransactionType;

/**
 * Reads the account statement of BAC Credomatic (Costa Rica), an old Excel file ({@code .xls}):
 * some lines about the account (with its currency in the "Producto" one), a header row, the
 * movements and a summary. Only the rows after the header that start with a date are movements; the
 * columns are found by their titles.
 */
@Component
class BacStatementReader {

	private static final String DATE = "Fecha";
	private static final String REFERENCE = "Referencia";
	private static final String DESCRIPTION = "Descripción";
	private static final String DEBITS = "Débitos";
	private static final String CREDITS = "Créditos";
	private static final List<String> COLUMNS = List.of(DATE, REFERENCE, DESCRIPTION, DEBITS, CREDITS);

	private static final Pattern DATE_PATTERN = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
	private static final Pattern CURRENCY_PATTERN = Pattern.compile("[A-Z]{3}");
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
			.withResolverStyle(ResolverStyle.STRICT);

	Statement read(byte[] file) {
		Sheet sheet;
		try (Workbook workbook = new HSSFWorkbook(new ByteArrayInputStream(file))) {
			sheet = workbook.getSheetAt(0);
		} catch (IOException | RuntimeException ex) {
			// Another kind of file, or a damaged one: the library throws many exception types.
			throw Statement.invalidFile();
		}
		return read(sheet);
	}

	private static Statement read(Sheet sheet) {
		String currencyCode = null;
		Map<String, Integer> columns = null;
		List<StatementRow> rows = new ArrayList<>();
		for (Row row : sheet) {
			if (columns == null) {
				if (text(row.getCell(0)).equals("Producto")) {
					currencyCode = currency(row);
				}
				columns = columns(row);
			} else if (DATE_PATTERN.matcher(text(row.getCell(columns.get(DATE)))).matches()) {
				StatementRow movement = movement(row, columns);
				if (movement != null) {
					rows.add(movement);
				}
			}
		}
		if (columns == null) {
			throw Statement.invalidFile();
		}
		return new Statement(currencyCode, rows);
	}

	private static String currency(Row row) {
		for (Cell cell : row) {
			if (CURRENCY_PATTERN.matcher(text(cell)).matches()) {
				return text(cell);
			}
		}
		return null;
	}

	/** Where each column is, or {@code null} when this isn't the header row. */
	private static Map<String, Integer> columns(Row row) {
		Map<String, Integer> columns = new HashMap<>();
		for (Cell cell : row) {
			if (COLUMNS.contains(text(cell))) {
				columns.putIfAbsent(text(cell), cell.getColumnIndex());
			}
		}
		return columns.size() == COLUMNS.size() ? columns : null;
	}

	/** {@code null} for a movement of 0: it changes nothing, and an amount is always positive. */
	private static StatementRow movement(Row row, Map<String, Integer> columns) {
		int line = row.getRowNum() + 1;
		BigDecimal debit = amount(row, columns, DEBITS);
		BigDecimal credit = amount(row, columns, CREDITS);
		if (debit.signum() == 0 && credit.signum() == 0) {
			return null;
		}
		if (debit.signum() < 0 || credit.signum() < 0 || (debit.signum() > 0 && credit.signum() > 0)) {
			throw Statement.invalidRow(line, DEBITS);
		}
		LocalDate date;
		try {
			date = LocalDate.parse(text(row.getCell(columns.get(DATE))), DATE_FORMAT);
		} catch (DateTimeException ex) {
			throw Statement.invalidRow(line, DATE);
		}
		String description = text(row.getCell(columns.get(DESCRIPTION)));
		String reference = text(row.getCell(columns.get(REFERENCE)));
		if (description.isEmpty()) {
			throw Statement.invalidRow(line, DESCRIPTION);
		}
		return new StatementRow(line, date, description,
				debit.signum() > 0 ? TransactionType.OUTFLOW : TransactionType.INFLOW,
				debit.signum() > 0 ? debit : credit, null, null, reference.isEmpty() ? null : reference, description);
	}

	private static BigDecimal amount(Row row, Map<String, Integer> columns, String column) {
		Cell cell = row.getCell(columns.get(column));
		if (cell == null || cell.getCellType() == CellType.BLANK) {
			return BigDecimal.ZERO;
		}
		if (cell.getCellType() != CellType.NUMERIC) {
			throw Statement.invalidRow(row.getRowNum() + 1, column);
		}
		// valueOf uses the number's shortest text (15270.08), not its exact binary value.
		return BigDecimal.valueOf(cell.getNumericCellValue()).setScale(Decimals.MAX_AMOUNT, RoundingMode.HALF_UP);
	}

	/** The cell's text without repeated spaces, which the bank uses to align it; empty when it has none. */
	private static String text(Cell cell) {
		return cell == null || cell.getCellType() != CellType.STRING ? ""
				: cell.getStringCellValue().replaceAll("\\s+", " ").strip();
	}
}
