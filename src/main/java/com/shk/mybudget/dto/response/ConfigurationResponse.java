package com.shk.mybudget.dto.response;

/**
 * One of the user's settings. {@code value} is always text (e.g. a currency code), so related
 * objects are not embedded.
 *
 * @param description optional text written by the user; {@code null} when not given
 */
public record ConfigurationResponse(
		String name,
		String value,
		String description,
		long version) {
}
