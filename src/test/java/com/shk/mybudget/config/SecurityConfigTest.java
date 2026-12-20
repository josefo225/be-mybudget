package com.shk.mybudget.config;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderInitializationException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.controller.CurrencyController;
import com.shk.mybudget.service.CurrencyService;

/**
 * Who can call the API, checked on one endpoint. The decoder is mocked (Spring Boot's own
 * checks the signature, {@code iss}, {@code aud} and {@code exp}); the roles converter is real.
 */
@WebMvcTest(CurrencyController.class)
@Import({ SecurityConfig.class, CorsConfig.class, CurrentUser.class })
@EnableConfigurationProperties(MybudgetProperties.class)
class SecurityConfigTest {

	private static final String PATH = "/api/v1/currencies";
	private static final String ORIGIN = "http://localhost:5173";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private CurrencyService currencyService;

	@Test
	void withoutATokenIs401() throws Exception {
		mockMvc.perform(get(PATH))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
				.andExpect(jsonPath("$.code").value("auth.unauthenticated"))
				.andExpect(jsonPath("$.requestId").isNotEmpty());
		verifyNoInteractions(currencyService);
	}

	@Test
	void anInvalidTokenIs401WithoutTheReason() throws Exception {
		when(jwtDecoder.decode("bad")).thenThrow(new BadJwtException("the reason"));

		mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("auth.unauthenticated"))
				.andExpect(jsonPath("$.detail").value("A valid access token is required."));
	}

	@Test
	void whenGatekeeperCannotBeReachedIs500NotA401() throws Exception {
		// On the first token (reading gatekeeper's settings), and later (reading its keys).
		when(jwtDecoder.decode("token")).thenThrow(
				new JwtDecoderInitializationException("connection refused", new RuntimeException()),
				new JwtException("connection refused"));

		for (int i = 0; i < 2; i++) {
			mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
					.andExpect(status().isInternalServerError())
					.andExpect(jsonPath("$.code").value("server.error"))
					.andExpect(jsonPath("$.requestId").isNotEmpty());
		}
	}

	@Test
	void aTokenWithoutTheUserRoleIs403() throws Exception {
		tokenWithRoles(List.of("OTHER"));

		mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("auth.forbidden"));
		verifyNoInteractions(currencyService);
	}

	@Test
	void aTokenWithTheUserRoleIsAccepted() throws Exception {
		tokenWithRoles(List.of("USER"));

		mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
				.andExpect(status().isOk());
	}

	@Test
	void writesNeedNoCsrfToken() throws Exception {
		tokenWithRoles(List.of("USER"));

		// Past security: the endpoint has no POST.
		mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
				.andExpect(status().isMethodNotAllowed());
	}

	@Test
	void unknownPathsAreClosedToo() throws Exception {
		mockMvc.perform(get("/anything")).andExpect(status().isUnauthorized());
	}

	@Test
	void thePreflightNeedsNoTokenAndErrorsCarryTheCorsHeaders() throws Exception {
		mockMvc.perform(options(PATH)
				.header(HttpHeaders.ORIGIN, ORIGIN)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "Authorization"));
		// Without them the browser would hide the 401 from the frontend.
		mockMvc.perform(get(PATH).header(HttpHeaders.ORIGIN, ORIGIN))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));
	}

	private void tokenWithRoles(List<String> roles) {
		when(jwtDecoder.decode("token")).thenReturn(Jwt.withTokenValue("token")
				.header("alg", "RS256")
				.subject(UUID.randomUUID().toString())
				.claim("roles", roles)
				.build());
	}
}
