package com.shk.mybudget.dto.response;

import java.math.BigDecimal;

/**
 * A transfer between two accounts: its two transactions, with their amounts exactly as stored.
 *
 * @param from the money out (an {@code OUTFLOW})
 * @param to   the money in (an {@code INFLOW})
 * @param rate {@code to.amount / from.amount}, rounded to the user's decimals
 */
public record TransferResponse(TransactionResponse from, TransactionResponse to, BigDecimal rate) {
}
