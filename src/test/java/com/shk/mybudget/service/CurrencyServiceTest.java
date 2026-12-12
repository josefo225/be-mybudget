package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.mapper.CurrencyMapper;
import com.shk.mybudget.repository.CurrencyRepository;

class CurrencyServiceTest {

	@Test
	void listReturnsCurrenciesSortedByCode() {
		CurrencyRepository repository = mock(CurrencyRepository.class);
		CurrencyMapper mapper = mock(CurrencyMapper.class);
		List<Currency> currencies = List.of(new Currency());
		List<CurrencyResponse> responses = List.of(new CurrencyResponse("USD", "US dollar", "$"));
		when(repository.findAll(Sort.by("code"))).thenReturn(currencies);
		when(mapper.toResponses(currencies)).thenReturn(responses);

		assertThat(new CurrencyService(repository, mapper).list()).isEqualTo(responses);
	}
}
