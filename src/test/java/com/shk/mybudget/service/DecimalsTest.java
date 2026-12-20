package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class DecimalsTest {

	@Test
	void roundsHalfUpToEachNumberOfDecimals() {
		Decimals decimals = new Decimals(2, 3);

		assertThat(decimals.roundAmount(new BigDecimal("10.1250"))).isEqualTo(new BigDecimal("10.13"));
		assertThat(decimals.roundAmount(new BigDecimal("-10.1250"))).isEqualTo(new BigDecimal("-10.13"));
		assertThat(decimals.roundRate(new BigDecimal("0.001950"))).isEqualTo(new BigDecimal("0.002"));
	}

	@Test
	void fillsWithZerosAndAllowsNoDecimals() {
		assertThat(new Decimals(4, 6).roundAmount(BigDecimal.ZERO)).isEqualTo(new BigDecimal("0.0000"));
		assertThat(new Decimals(0, 6).roundAmount(new BigDecimal("1000.5"))).isEqualTo(new BigDecimal("1001"));
	}
}
