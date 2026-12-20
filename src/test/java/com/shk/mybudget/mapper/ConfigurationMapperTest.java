package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.request.ConfigurationUpdateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;

class ConfigurationMapperTest {

	private final ConfigurationMapper mapper = Mappers.getMapper(ConfigurationMapper.class);

	@Test
	void toResponseMapsNameValueDescriptionAndVersion() {
		Configuration configuration = new Configuration();
		configuration.setId(5L);
		configuration.setUserId(UUID.randomUUID());
		configuration.setName("baseCurrency");
		configuration.setValue("USD");
		configuration.setDescription("Main currency");
		configuration.setVersion(2);

		assertThat(mapper.toResponse(configuration))
				.isEqualTo(new ConfigurationResponse("baseCurrency", "USD", "Main currency", 2));
	}

	@Test
	void toEntityCopiesNameValueAndDescriptionOnly() {
		Configuration configuration = mapper.toEntity(
				new ConfigurationCreateRequest("baseCurrency", "EUR", "Main currency"));

		assertThat(configuration.getName()).isEqualTo("baseCurrency");
		assertThat(configuration.getValue()).isEqualTo("EUR");
		assertThat(configuration.getDescription()).isEqualTo("Main currency");
		assertThat(configuration.getId()).isNull();
		assertThat(configuration.getUserId()).isNull();
		assertThat(configuration.getVersion()).isZero();
	}

	@Test
	void updateCopiesValueAndDescriptionOnly() {
		Configuration configuration = new Configuration();
		configuration.setName("amountDecimals");
		configuration.setValue("2");
		configuration.setVersion(3);

		mapper.update(new ConfigurationUpdateRequest("4", "More detail", 1L), configuration);

		assertThat(configuration.getName()).isEqualTo("amountDecimals");
		assertThat(configuration.getValue()).isEqualTo("4");
		assertThat(configuration.getDescription()).isEqualTo("More detail");
		assertThat(configuration.getVersion()).isEqualTo(3);
	}
}
