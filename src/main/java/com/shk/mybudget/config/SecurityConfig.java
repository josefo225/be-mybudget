package com.shk.mybudget.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoderInitializationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Who can call the API: users with an access token issued by gatekeeper for mybudget and the
 * {@code USER} role. Spring Boot's decoder checks the token (signature, {@code iss},
 * {@code aud}, {@code exp}) with the {@code spring.security.oauth2.resourceserver.jwt.*}
 * settings. Closed by default: a new path needs the role unless it is opened here. 401 and 403
 * are Problem Details from {@code GlobalExceptionHandler}.
 */
@Configuration
public class SecurityConfig {

	/** The role every endpoint needs, granted to the user in gatekeeper for mybudget. */
	private static final String USER_ROLE = "USER";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) throws Exception {
		BearerTokenAuthenticationEntryPoint bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();
		BearerTokenAccessDeniedHandler bearerAccessDenied = new BearerTokenAccessDeniedHandler();
		// gatekeeper can't be reached to check the token (its settings on the first use, its keys
		// later): the usual 500 Problem Details, not a 401 (the token may be fine).
		Filter gatekeeperUnreachable = (request, response, chain) -> {
			try {
				chain.doFilter(request, response);
			} catch (JwtDecoderInitializationException | AuthenticationServiceException ex) {
				exceptionResolver.resolveException((HttpServletRequest) request, (HttpServletResponse) response, null, ex);
			}
		};
		http
				// The rules are in CorsConfig; browsers send the preflight without a token.
				.cors(Customizer.withDefaults())
				.authorizeHttpRequests(auth -> auth
						// The actuator runs on its own private port (8092), never exposed publicly.
						.requestMatchers(EndpointRequest.toAnyEndpoint()).permitAll()
						.requestMatchers("/error").permitAll()
						// API description: only enabled in the local profile (404 elsewhere).
						.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.anyRequest().hasRole(USER_ROLE))
				.oauth2ResourceServer(resourceServer -> resourceServer
						.jwt(jwt -> jwt.jwtAuthenticationConverter(rolesConverter()))
						// Spring's standard WWW-Authenticate header, then the Problem Details body.
						.authenticationEntryPoint((request, response, ex) -> {
							bearerEntryPoint.commence(request, response, ex);
							exceptionResolver.resolveException(request, response, null, ex);
						})
						.accessDeniedHandler((request, response, ex) -> {
							bearerAccessDenied.handle(request, response, ex);
							exceptionResolver.resolveException(request, response, null, ex);
						}))
				.addFilterBefore(gatekeeperUnreachable, BearerTokenAuthenticationFilter.class)
				// The token travels in a header, never sent by the browser on its own: no session, no CSRF.
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(AbstractHttpConfigurer::disable)
				.requestCache(cache -> cache.disable());
		return http.build();
	}

	/** The {@code roles} claim (the user's roles in mybudget) as {@code ROLE_*} authorities. */
	static JwtAuthenticationConverter rolesConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName("roles");
		authorities.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}
}
