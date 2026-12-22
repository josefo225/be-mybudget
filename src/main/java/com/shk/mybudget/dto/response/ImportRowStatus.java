package com.shk.mybudget.dto.response;

/** What the preview suggests for a row of the file. */
public enum ImportRowStatus {
	/** Not found among the account's transactions: create it. */
	NEW,
	/** The user probably recorded it already: reconcile that transaction. */
	MATCHED,
	/** Imported before: it is skipped. */
	IMPORTED
}
