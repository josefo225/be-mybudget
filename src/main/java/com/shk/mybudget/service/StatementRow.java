package com.shk.mybudget.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionType;

/**
 * A movement read from an imported file, whatever its format.
 *
 * @param line            its line in the file (from 1), for error messages
 * @param exchangeRate    {@code null} when the file doesn't have it
 * @param categoryPath    names from the root, e.g. {@code Food > Restaurants}; {@code null} when the
 *                        file doesn't have it
 * @param bankReference   {@code null} when the file doesn't have it; banks repeat it
 * @param bankDescription never {@code null}
 */
public record StatementRow(
		int line,
		LocalDate date,
		String description,
		TransactionType type,
		BigDecimal amount,
		BigDecimal exchangeRate,
		String categoryPath,
		String bankReference,
		String bankDescription) {
}
