package com.shk.mybudget.exception;

/**
 * The request is well formed but breaks a business rule (e.g. transfer to the same account).
 * Maps to 422.
 */
public class BusinessRuleException extends RuntimeException {

	public BusinessRuleException(String message) {
		super(message);
	}
}
