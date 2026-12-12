package com.shk.mybudget.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	@Test
	void notFoundReturns404WithCodeAndId() {
		ProblemDetail problem = handler.handleNotFound(new ResourceNotFoundException("Account", 42));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
		assertThat(problem.getDetail()).isEqualTo("Account with id 42 was not found");
		assertThat(problem.getProperties())
				.containsEntry("code", "account.notFound")
				.containsEntry("args", Map.of("id", 42));
	}

	@Test
	void businessRuleReturns422WithCodeAndArgs() {
		ProblemDetail problem = handler.handleBusinessRule(
				new BusinessRuleException("currency.unknown", "Unknown currency: EUR", Map.of("currencyCode", "EUR")));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT.value());
		assertThat(problem.getDetail()).isEqualTo("Unknown currency: EUR");
		assertThat(problem.getProperties())
				.containsEntry("code", "currency.unknown")
				.containsEntry("args", Map.of("currencyCode", "EUR"));
	}

	@Test
	void businessRuleWithoutArgsHasNoArgsProperty() {
		ProblemDetail problem = handler.handleBusinessRule(new BusinessRuleException("some.rule", "Some rule"));

		assertThat(problem.getProperties()).containsEntry("code", "some.rule").doesNotContainKey("args");
	}

	@Test
	void optimisticLockReturns409() {
		ProblemDetail problem = handler.handleOptimisticLock(mock(ObjectOptimisticLockingFailureException.class));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
		assertThat(problem.getDetail()).isEqualTo("The resource was modified by another request. Reload it and try again.");
		assertThat(problem.getProperties()).containsEntry("code", "conflict.version");
	}

	@Test
	void dataIntegrityViolationReturns409WithoutDatabaseMessage() {
		ProblemDetail problem = handler.handleDataIntegrity(
				new DataIntegrityViolationException("duplicate key value violates unique constraint"));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
		assertThat(problem.getDetail()).isEqualTo("The request conflicts with existing data. Reload it and try again.");
		assertThat(problem.getProperties()).containsEntry("code", "conflict.data");
	}

	@Test
	void invalidSortPropertyReturns400() {
		PropertyReferenceException ex = mock(PropertyReferenceException.class);
		when(ex.getPropertyName()).thenReturn("balance");

		ProblemDetail problem = handler.handleInvalidSort(ex);

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
		assertThat(problem.getDetail()).isEqualTo("Unknown property: balance");
		assertThat(problem.getProperties())
				.containsEntry("code", "request.invalidSort")
				.containsEntry("args", Map.of("property", "balance"));
	}

	@Test
	void unexpectedErrorReturns500WithoutInternalDetails() {
		ProblemDetail problem = handler.handleUnexpected(new IllegalStateException("secret internals"));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
		assertThat(problem.getDetail()).isEqualTo("An unexpected error occurred.");
		assertThat(problem.getProperties()).containsEntry("code", "server.error");
	}

	@Test
	void springMvcErrorGetsRequestInvalidCode() throws Exception {
		HttpMessageNotReadableException ex = new HttpMessageNotReadableException("Malformed JSON",
				new MockHttpInputMessage(new byte[0]));

		ResponseEntity<Object> response = handler.handleException(ex, webRequest());

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(((ProblemDetail) response.getBody()).getProperties()).containsEntry("code", "request.invalid");
	}

	@Test
	void springMvcErrorWithoutBodyGetsRequestInvalidCode() throws Exception {
		ResponseEntity<Object> response = handler.handleException(
				new HttpRequestMethodNotSupportedException("DELETE"), webRequest());

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		assertThat(((ProblemDetail) response.getBody()).getProperties()).containsEntry("code", "request.invalid");
	}

	@Test
	void validationErrorKeepsFirstErrorOfEachField() {
		BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
		bindingResult.addError(fieldError("name", "NotBlank", "must not be blank"));
		bindingResult.addError(fieldError("name", "Size", "size must be between 0 and 120"));
		bindingResult.addError(fieldError("version", "NotNull", "must not be null"));

		ProblemDetail problem = validationProblem(bindingResult);

		assertThat(problem.getProperties())
				.containsEntry("code", "request.validation")
				.containsEntry("errors", Map.of(
						"name", Map.of("code", "NotBlank", "message", "must not be blank"),
						"version", Map.of("code", "NotNull", "message", "must not be null")));
	}

	record SizedRequest(@NotBlank String name, @Size(min = 3, max = 3) String currencyCode) {
	}

	@Test
	void validationErrorIncludesConstraintLimitsAsArgs() {
		SizedRequest target = new SizedRequest("Savings", "US");
		BindingResult bindingResult = new BeanPropertyBindingResult(target, "request");
		new SpringValidatorAdapter(Validation.buildDefaultValidatorFactory().getValidator())
				.validate(target, bindingResult);

		ProblemDetail problem = validationProblem(bindingResult);

		@SuppressWarnings("unchecked")
		Map<String, Map<String, Object>> errors = (Map<String, Map<String, Object>>) problem.getProperties().get("errors");
		assertThat(errors).containsOnlyKeys("currencyCode");
		assertThat(errors.get("currencyCode"))
				.containsEntry("code", "Size")
				.containsEntry("args", Map.of("max", 3, "min", 3));
	}

	private ProblemDetail validationProblem(BindingResult bindingResult) {
		MethodArgumentNotValidException ex = new MethodArgumentNotValidException(mock(MethodParameter.class), bindingResult);
		ResponseEntity<Object> response = handler.handleMethodArgumentNotValid(ex, new HttpHeaders(),
				HttpStatus.BAD_REQUEST, webRequest());
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		return (ProblemDetail) response.getBody();
	}

	private static FieldError fieldError(String field, String code, String message) {
		return new FieldError("request", field, null, false, new String[] {code}, null, message);
	}

	private static ServletWebRequest webRequest() {
		return new ServletWebRequest(new MockHttpServletRequest());
	}
}
