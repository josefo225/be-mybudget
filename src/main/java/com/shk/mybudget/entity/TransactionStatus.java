package com.shk.mybudget.entity;

/**
 * Status of a transaction. Mapped to the PostgreSQL enum {@code transaction_status}.
 */
public enum TransactionStatus {
	/** The account's initial balance: one per account. */
	INITIAL,
	/** Planned, not happened yet. */
	PROJECTED,
	/** Happened, not yet in the bank. */
	PENDING,
	/** Confirmed against the bank statement. */
	RECONCILED
}
