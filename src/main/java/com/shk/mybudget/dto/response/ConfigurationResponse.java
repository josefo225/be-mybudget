package com.shk.mybudget.dto.response;

/**
 * One of the user's settings. {@code value} is always text (e.g. a currency code), so related
 * objects are not embedded.
 */
public record ConfigurationResponse(
		String name,
		String value,
		long version) {
}
