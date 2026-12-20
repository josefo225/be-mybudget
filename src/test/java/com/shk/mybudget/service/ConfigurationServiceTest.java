package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.request.ConfigurationUpdateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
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

	@Test
	void createRejectsDecimalsOutOfRangeOrNotANumber() {
		for (String value : List.of("5", "-1", "two", "1.5", "10")) {
			assertThatThrownBy(() -> service.create(new ConfigurationCreateRequest("amountDecimals", value, null)))
					.isInstanceOfSatisfying(BusinessRuleException.class, ex -> {
						assertThat(ex.getCode()).isEqualTo("configuration.invalidValue");
						assertThat(ex.getArgs()).isEqualTo(Map.of("name", "amountDecimals", "min", 0, "max", 4));
					});
		}
		verify(configurationRepository, never()).save(any());
	}

	@Test
	void createAcceptsTheMaximumOfEachDecimalsSetting() {
		when(configurationMapper.toEntity(any())).thenReturn(new Configuration());
		when(configurationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		service.create(new ConfigurationCreateRequest("amountDecimals", "4", null));
		service.create(new ConfigurationCreateRequest("rateDecimals", "6", null));

		verify(configurationRepository, times(2)).save(any());
	}

	@Test
	void updateChangesAStoredSetting() {
		Configuration stored = configuration("amountDecimals", "2");
		stored.setVersion(1);
		ConfigurationUpdateRequest request = new ConfigurationUpdateRequest("3", null, 1L);
		ConfigurationResponse response = new ConfigurationResponse("amountDecimals", "3", null, 2);
		when(configurationRepository.findByUserIdAndName(USER_ID, "amountDecimals")).thenReturn(Optional.of(stored));
		when(configurationRepository.saveAndFlush(stored)).thenReturn(stored);
		when(configurationMapper.toResponse(stored)).thenReturn(response);

		assertThat(service.update("amountDecimals", request)).isEqualTo(response);
		verify(configurationMapper).update(request, stored);
	}

	@Test
	void updateRejectsTheBaseCurrencyUnknownNamesAndInvalidValues() {
		when(configurationRepository.findByUserIdAndName(USER_ID, "rateDecimals"))
				.thenReturn(Optional.of(configuration("rateDecimals", "2")));

		assertUpdateRejected("baseCurrency", "EUR", "configuration.alreadySet");
		assertUpdateRejected("theme", "dark", "configuration.unknown");
		assertUpdateRejected("rateDecimals", "7", "configuration.invalidValue");
	}

	@Test
	void updateOfASettingThatIsNotSetThrowsNotFound() {
		when(configurationRepository.findByUserIdAndName(USER_ID, "amountDecimals")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.update("amountDecimals", new ConfigurationUpdateRequest("2", null, 0L)))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void updateWithStaleVersionThrowsConflict() {
		when(configurationRepository.findByUserIdAndName(USER_ID, "amountDecimals"))
				.thenReturn(Optional.of(configuration("amountDecimals", "2")));

		assertThatThrownBy(() -> service.update("amountDecimals", new ConfigurationUpdateRequest("3", null, 9L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(configurationRepository, never()).saveAndFlush(any());
	}

	@Test
	void decimalsAreTheDefaultsWhenNotSet() {
		when(configurationRepository.findByUserIdOrderByName(USER_ID))
				.thenReturn(List.of(configuration("baseCurrency", "USD")));

		assertThat(service.decimals()).isEqualTo(new Decimals(4, 6));
	}

	@Test
	void decimalsUseEachStoredSettingOnItsOwn() {
		when(configurationRepository.findByUserIdOrderByName(USER_ID)).thenReturn(
				List.of(configuration("amountDecimals", "2")),
				List.of(configuration("amountDecimals", "0"), configuration("rateDecimals", "3")));

		assertThat(service.decimals()).isEqualTo(new Decimals(2, 6));
		assertThat(service.decimals()).isEqualTo(new Decimals(0, 3));
	}

	private void assertUpdateRejected(String name, String value, String code) {
		assertThatThrownBy(() -> service.update(name, new ConfigurationUpdateRequest(value, null, 0L)))
				.isInstanceOfSatisfying(BusinessRuleException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
		verify(configurationRepository, never()).saveAndFlush(any());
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
