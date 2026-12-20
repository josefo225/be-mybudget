package com.shk.mybudget.entity;

/**
 * Direction of a transaction. Mapped to the PostgreSQL enum {@code transaction_type}.
 */
public enum TransactionType {
	/** Money into the account. */
	INFLOW,
	/** Money out of the account. */
	OUTFLOW
}
