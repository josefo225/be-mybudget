package com.shk.mybudget.config;

import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Single place that resolves the user of the current request: the {@code sub} (gatekeeper's
 * user id) of its access token.
 */
@Component
public class CurrentUser {

	public UUID id() {
		if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
			return UUID.fromString(token.getToken().getSubject());
		}
		// SecurityConfig lets no request reach a service without a token, so this is a bug.
		throw new IllegalStateException("No authenticated user");
	}
}
