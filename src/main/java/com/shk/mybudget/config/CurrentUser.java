package com.shk.mybudget.config;

import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Single place that resolves the user of the current request.
 */
@Component
public class CurrentUser {

	// TEMPORARY: there is no security yet, so every request acts as this fixed user.
	// Replace with the user id from the JWT "sub" claim when the auth server feature is done.
	private static final UUID TEMPORARY_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	public UUID id() {
		return TEMPORARY_USER_ID;
	}
}
