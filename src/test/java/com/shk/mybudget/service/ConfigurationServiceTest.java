package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.mapper.ConfigurationMapper;
import com.shk.mybudget.repository.ConfigurationRepository;
import com.shk.mybudget.repository.CurrencyRepository;

@ExtendWith(MockitoExtension.class)
class ConfigurationServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Mock
	private ConfigurationRepository configurationRepository;
	@Mock
	private CurrencyRepository currencyRepository;
	@Mock
	private ConfigurationMapper configurationMapper;
	@Mock
	private CurrentUser currentUser;

	@InjectMocks
	private ConfigurationService service;

	@BeforeEach
	void setUp() {
		// Not every test reaches the user lookup.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
	}

	@Test
	void listReturnsTheUsersSettings() {
		Configuration stored = configuration("baseCurrency", "USD");
		ConfigurationResponse response = new ConfigurationResponse("baseCurrency", "USD", null, 0);
		when(configurationRepository.findByUserIdOrderByName(USER_ID)).thenReturn(List.of(stored));
		when(configurationMapper.toResponse(stored)).thenReturn(response);

		assertThat(service.list()).containsExactly(response);
	}

	@Test
	void listIsEmptyWhenNothingIsSet() {
		when(configurationRepository.findByUserIdOrderByName(USER_ID)).thenReturn(List.of());

		assertThat(service.list()).isEmpty();
	}

	@Test
	void createSavesBaseCurrencyForTheUser() {
		ConfigurationCreateRequest request = new ConfigurationCreateRequest("baseCurrency", "EUR", null);
		Configuration mapped = configuration("baseCurrency", "EUR");
		ConfigurationResponse response = new ConfigurationResponse("baseCurrency", "EUR", null, 0);
		when(configurationRepository.existsByUserIdAndName(USER_ID, "baseCurrency")).thenReturn(false);
		when(currencyRepository.findByCode("EUR")).thenReturn(Optional.of(currency("EUR")));
		when(configurationMapper.toEntity(request)).thenReturn(mapped);
		when(configurationRepository.save(mapped)).thenReturn(mapped);
		when(configurationMapper.toResponse(mapped)).thenReturn(response);

		assertThat(service.create(request)).isEqualTo(response);
		assertThat(mapped.getUserId()).isEqualTo(USER_ID);
	}

	@Test
	void createRejectsUnknownSettingName() {
		assertThatThrownBy(() -> service.create(new ConfigurationCreateRequest("theme", "dark", null)))
				.isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("configuration.unknown");
					assertThat(ex.getArgs()).isEqualTo(Map.of("name", "theme"));
				});
		verify(configurationRepository, never()).save(any());
	}

	@Test
	void createRejectsSettingThatIsAlreadySet() {
		when(configurationRepository.existsByUserIdAndName(USER_ID, "baseCurrency")).thenReturn(true);

		assertThatThrownBy(() -> service.create(new ConfigurationCreateRequest("baseCurrency", "EUR", null)))
				.isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("configuration.alreadySet");
					assertThat(ex.getArgs()).isEqualTo(Map.of("name", "baseCurrency"));
				});
		verify(configurationRepository, never()).save(any());
	}

	@Test
	void createRejectsUnknownCurrency() {
		when(configurationRepository.existsByUserIdAndName(USER_ID, "baseCurrency")).thenReturn(false);
		when(currencyRepository.findByCode("ZZZ")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.create(new ConfigurationCreateRequest("baseCurrency", "ZZZ", null)))
				.isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("currency.unknown");
					assertThat(ex.getArgs()).isEqualTo(Map.of("currencyCode", "ZZZ"));
				});
		verify(configurationRepository, never()).save(any());
	}

	@Test
	void baseCurrencyReturnsTheStoredCurrency() {
		Currency eur = currency("EUR");
		when(configurationRepository.findByUserIdAndName(USER_ID, "baseCurrency"))
				.thenReturn(Optional.of(configuration("baseCurrency", "EUR")));
		when(currencyRepository.findByCode("EUR")).thenReturn(Optional.of(eur));

		assertThat(service.baseCurrency()).isSameAs(eur);
	}

	@Test
	void baseCurrencyMissingIsABusinessRuleError() {
		when(configurationRepository.findByUserIdAndName(USER_ID, "baseCurrency")).thenReturn(Optional.empty());

		assertThatThrownBy(service::baseCurrency)
				.isInstanceOfSatisfying(BusinessRuleException.class,
						ex -> assertThat(ex.getCode()).isEqualTo("configuration.baseCurrencyMissing"));
	}

	private static Configuration configuration(String name, String value) {
		Configuration configuration = new Configuration();
		configuration.setName(name);
		configuration.setValue(value);
		return configuration;
	}

	private static Currency currency(String code) {
		Currency currency = new Currency();
		currency.setCode(code);
		return currency;
	}
}
