package com.shk.mybudget.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	@Test
	void notFoundReturns404WithMessage() {
		ProblemDetail problem = handler.handleNotFound(new ResourceNotFoundException("Account", 42));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
		assertThat(problem.getDetail()).isEqualTo("Account with id 42 was not found");
	}

	@Test
	void businessRuleReturns422WithMessage() {
		ProblemDetail problem = handler.handleBusinessRule(new BusinessRuleException("Cannot transfer to the same account"));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT.value());
		assertThat(problem.getDetail()).isEqualTo("Cannot transfer to the same account");
	}

	@Test
	void optimisticLockReturns409() {
		ProblemDetail problem = handler.handleOptimisticLock(mock(ObjectOptimisticLockingFailureException.class));

		assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
		assertThat(problem.getDetail()).isEqualTo("The resource was modified by another request. Reload it and try again.");
	}
}
