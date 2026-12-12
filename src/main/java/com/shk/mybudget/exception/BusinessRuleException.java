package com.shk.mybudget.exception;

import java.util.Map;

/**
 * The request is well formed but breaks a business rule (e.g. an unknown currency). Maps to 422.
 * <p>
 * The {@code code} (e.g. {@code currency.unknown}) and {@code args} let the frontend show the
 * message in the user's language; the message itself is English. Every code is listed in
 * FRONTEND.md.
 */
public class BusinessRuleException extends RuntimeException {

	private final String code;
	private final Map<String, Object> args;

	public BusinessRuleException(String code, String message, Map<String, Object> args) {
		super(message);
		this.code = code;
		this.args = args;
	}

	public BusinessRuleException(String code, String message) {
		this(code, message, Map.of());
	}

	public String getCode() {
		return code;
	}

	public Map<String, Object> getArgs() {
		return args;
	}
}
