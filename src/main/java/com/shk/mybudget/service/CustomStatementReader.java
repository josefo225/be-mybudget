package com.shk.mybudget.service;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;
import org.springframework.stereotype.Component;

import com.shk.mybudget.entity.TransactionType;

/**
 * Reads mybudget's own CSV, for banks without a reader. The first line has the column names, in any
 * order: {@code date} (YYYY-MM-DD), {@code description}, {@code type} (INFLOW or OUTFLOW) and
 * {@code amount} (positive, with a decimal point) are required; {@code exchangeRate},
 * {@code category} (its path, e.g. {@code Food > Restaurants}), {@code bankReference} and
 * {@code bankDescription} (the description when empty) are optional. The separator is a comma or a
 * semicolon (Excel's in Spanish).
 */
@Component
class CustomStatementReader {

	private static final List<String> REQUIRED = List.of("date", "description", "type", "amount");

	Statement read(byte[] file) {
		String text = decode(file);
		String header = text.lines().findFirst().orElse("");
		CSVFormat format = CSVFormat.DEFAULT.builder()
				.setDelimiter(header.contains(";") ? ';' : ',')
				.setHeader()
				.setSkipHeaderRecord(true)
				.setIgnoreHeaderCase(true)
				// Excel can also leave empty columns at the end.
				.setAllowMissingColumnNames(true)
				.setDuplicateHeaderMode(DuplicateHeaderMode.ALLOW_EMPTY)
				.setIgnoreSurroundingSpaces(true)
				.setTrim(true)
				.get();
		try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
			List<String> names = parser.getHeaderNames().stream().map(name -> name.toLowerCase(Locale.ROOT)).toList();
			if (!names.containsAll(REQUIRED)) {
				throw Statement.invalidFile();
			}
			List<StatementRow> rows = new ArrayList<>();
			for (CSVRecord row : parser) {
				// Excel can leave rows with only separators at the end.
				if (row.stream().anyMatch(value -> !value.isEmpty())) {
					rows.add(movement(row, (int) parser.getCurrentLineNumber()));
				}
			}
			return new Statement(null, rows);
		} catch (IOException | UncheckedIOException | IllegalArgumentException | IllegalStateException ex) {
			throw Statement.invalidFile();
		}
	}

	private static StatementRow movement(CSVRecord row, int line) {
		String description = text(row, line, "description", 255);
		String bankDescription = text(row, line, "bankDescription", 255);
		if (description == null) {
			throw Statement.invalidRow(line, "description");
		}
		return new StatementRow(line,
				required(row, line, "date", LocalDate::parse),
				description,
				required(row, line, "type", value -> TransactionType.valueOf(value.toUpperCase(Locale.ROOT))),
				required(row, line, "amount", value -> positive(value, 15, Decimals.MAX_AMOUNT)),
				optional(row, line, "exchangeRate", value -> positive(value, 13, Decimals.MAX_RATE)),
				optional(row, line, "category", value -> value),
				text(row, line, "bankReference", 120),
				bankDescription == null ? description : bankDescription);
	}

	private static String text(CSVRecord row, int line, String column, int maxLength) {
		String value = optional(row, line, column, text -> text);
		if (value != null && value.length() > maxLength) {
			throw Statement.invalidRow(line, column);
		}
		return value;
	}

	private static <T> T required(CSVRecord row, int line, String column, Function<String, T> parse) {
		T value = optional(row, line, column, parse);
		if (value == null) {
			throw Statement.invalidRow(line, column);
		}
		return value;
	}

	private static <T> T optional(CSVRecord row, int line, String column, Function<String, T> parse) {
		String value = row.isSet(column) ? row.get(column) : "";
		if (value.isEmpty()) {
			return null;
		}
		try {
			return parse.apply(value);
		} catch (DateTimeException | IllegalArgumentException | ArithmeticException ex) {
			throw Statement.invalidRow(line, column);
		}
	}

	/** Plain digits only: "1,500" could be 1500 or 1.5, so it is an error. */
	private static BigDecimal positive(String value, int integers, int decimals) {
		if (!value.matches("\\d{1," + integers + "}(\\.\\d{1," + decimals + "})?")) {
			throw new IllegalArgumentException("Not a plain number");
		}
		BigDecimal number = new BigDecimal(value).setScale(decimals);
		if (number.signum() == 0) {
			throw new IllegalArgumentException("Must be positive");
		}
		return number;
	}

	/** UTF-8; otherwise Windows' encoding, which Excel uses for its plain "CSV". */
	private static String decode(byte[] file) {
		String text;
		try {
			text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
		} catch (CharacterCodingException ex) {
			text = new String(file, Charset.forName("windows-1252"));
		}
		// Excel's "CSV UTF-8" starts with a byte order mark.
		return text.startsWith("\uFEFF") ? text.substring(1) : text;
	}
}
