package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.Currency;

class CurrencyMapperTest {

	private final CurrencyMapper mapper = Mappers.getMapper(CurrencyMapper.class);

	@Test
	void toResponsesMapsCodeNameAndSymbol() {
		Currency currency = new Currency();
		currency.setId(1L);
		currency.setCode("MXN");
		currency.setName("Mexican peso");
		currency.setSymbol("$");

		assertThat(mapper.toResponses(List.of(currency)))
				.containsExactly(new CurrencyResponse("MXN", "Mexican peso", "$"));
	}
}
