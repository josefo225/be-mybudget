package com.shk.mybudget.service;

import java.util.List;
import java.util.Map;

import com.shk.mybudget.exception.BusinessRuleException;

/**
 * The content of an imported file.
 *
 * @param currencyCode the account's currency according to the file; {@code null} when it doesn't say
 */
record Statement(String currencyCode, List<StatementRow> rows) {

	/** The file isn't what its format says (another kind of file, or without the expected columns). */
	static BusinessRuleException invalidFile() {
		return new BusinessRuleException("import.invalidFile", "The file doesn't have the expected format", Map.of());
	}

	static BusinessRuleException invalidRow(int line, String column) {
		return new BusinessRuleException("import.invalidRow", "Invalid value in line " + line + ", column " + column,
				Map.of("line", line, "column", column));
	}
}
