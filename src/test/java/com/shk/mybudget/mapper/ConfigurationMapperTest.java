package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;

class ConfigurationMapperTest {

	private final ConfigurationMapper mapper = Mappers.getMapper(ConfigurationMapper.class);

	@Test
	void toResponseMapsNameValueAndVersion() {
		Configuration configuration = new Configuration();
		configuration.setId(5L);
		configuration.setUserId(UUID.randomUUID());
		configuration.setName("baseCurrency");
		configuration.setValue("USD");
		configuration.setVersion(2);

		assertThat(mapper.toResponse(configuration)).isEqualTo(new ConfigurationResponse("baseCurrency", "USD", 2));
	}

	@Test
	void toEntityCopiesNameAndValueOnly() {
		Configuration configuration = mapper.toEntity(new ConfigurationCreateRequest("baseCurrency", "EUR"));

		assertThat(configuration.getName()).isEqualTo("baseCurrency");
		assertThat(configuration.getValue()).isEqualTo("EUR");
		assertThat(configuration.getId()).isNull();
		assertThat(configuration.getUserId()).isNull();
		assertThat(configuration.getVersion()).isZero();
	}
}
