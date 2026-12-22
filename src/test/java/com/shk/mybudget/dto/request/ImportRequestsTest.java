package com.shk.mybudget.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ImportRequestsTest {

	@Test
	void blankReferenceBecomesNull() {
		assertThat(row(" ").bankReference()).isNull();
		assertThat(row("REF").bankReference()).isEqualTo("REF");
	}

	private static ImportRowRequest row(String bankReference) {
		return new ImportRowRequest(null, null, null, null, null, null, bankReference, null, null);
	}
}
