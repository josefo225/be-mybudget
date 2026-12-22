package com.shk.mybudget.dto.request;

/** Format of an imported file: a bank's statement or mybudget's own CSV. */
public enum ImportFormat {
	/** BAC Credomatic (Costa Rica): the account statement in Excel ({@code .xls}). */
	BAC,
	/** mybudget's own CSV, for any other bank. */
	CUSTOM
}
