package com.shk.mybudget.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;

/**
 * A transaction. {@code amount} and {@code exchangeRate} are rounded to the user's decimals in
 * the list, and exactly as stored in a single transaction, so editing never loses decimals.
 *
 * @param amount       always positive, in the account's currency
 * @param exchangeRate from the account's currency to the user's base currency
 * @param baseAmount   {@code amount * exchangeRate}, in the base currency, always rounded to the
 *                     user's decimals
 * @param category     {@code null} when not categorized
 * @param transferTransactionId the other transaction of the transfer; {@code null} when it isn't one
 */
public record TransactionResponse(
		Long id,
		LocalDate date,
		AccountSummaryResponse account,
		String description,
		TransactionType type,
		BigDecimal amount,
		BigDecimal exchangeRate,
		BigDecimal baseAmount,
		CategorySummaryResponse category,
		TransactionStatus status,
		LocalDate bankDate,
		String bankReference,
		String bankDescription,
		Long transferTransactionId,
		long version) {
}
