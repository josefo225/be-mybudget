package com.shk.mybudget.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

/**
 * The current user's settings, stored as name/value pairs. Only known names are accepted:
 * <ul>
 * <li>{@code baseCurrency}: ISO 4217 code of an existing currency. Set when the user signs up;
 * there is no default. It can't be changed yet: changing it needs recalculating the exchange
 * rates of the user's transactions (backlog: "Change base currency").</li>
 * <li>{@code amountDecimals} (0-4, default 4) and {@code rateDecimals} (0-6, default 6): decimals
 * of the amounts and exchange rates the API returns. Only for display: stored values and
 * calculations keep all their decimals. They can be changed.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ConfigurationService {

	public static final String BASE_CURRENCY = "baseCurrency";

	private static final String AMOUNT_DECIMALS = "amountDecimals";
	private static final String RATE_DECIMALS = "rateDecimals";

	/** The decimals settings and their maximum, which is also their default. */
	private static final Map<String, Integer> MAX_DECIMALS = Map.of(
			AMOUNT_DECIMALS, Decimals.MAX_AMOUNT,
			RATE_DECIMALS, Decimals.MAX_RATE);

	private static final Logger log = LoggerFactory.getLogger(ConfigurationService.class);

	private final ConfigurationRepository configurationRepository;
	private final CurrencyRepository currencyRepository;
	private final ConfigurationMapper configurationMapper;
	private final CurrentUser currentUser;

	public ConfigurationService(ConfigurationRepository configurationRepository,
			CurrencyRepository currencyRepository, ConfigurationMapper configurationMapper, CurrentUser currentUser) {
		this.configurationRepository = configurationRepository;
		this.currencyRepository = currencyRepository;
		this.configurationMapper = configurationMapper;
		this.currentUser = currentUser;
	}

	/** The user's stored settings, sorted by name. No {@code baseCurrency} means signup isn't finished. */
	public List<ConfigurationResponse> list() {
		return configurationRepository.findByUserIdOrderByName(currentUser.id()).stream()
				.map(configurationMapper::toResponse)
				.toList();
	}

	@Transactional
	public ConfigurationResponse create(ConfigurationCreateRequest request) {
		String name = request.name();
		checkKnown(name);
		if (configurationRepository.existsByUserIdAndName(currentUser.id(), name)) {
			throw alreadySet(name);
		}
		checkValue(name, request.value());
		Configuration configuration = configurationMapper.toEntity(request);
		configuration.setUserId(currentUser.id());
		Configuration saved = configurationRepository.save(configuration);
		log.info("Configuration created: name={}", name);
		return configurationMapper.toResponse(saved);
	}

	/** Changes a setting that is already stored. The base currency can't be changed yet. */
	@Transactional
	public ConfigurationResponse update(String name, ConfigurationUpdateRequest request) {
		checkKnown(name);
		if (BASE_CURRENCY.equals(name)) {
			throw alreadySet(name);
		}
		Configuration configuration = configurationRepository.findByUserIdAndName(currentUser.id(), name)
				.orElseThrow(() -> new ResourceNotFoundException("Configuration", name));
		if (configuration.getVersion() != request.version()) {
			throw new ObjectOptimisticLockingFailureException(Configuration.class, name);
		}
		checkValue(name, request.value());
		configurationMapper.update(request, configuration);
		// Flushes so the response carries the new version.
		Configuration saved = configurationRepository.saveAndFlush(configuration);
		log.info("Configuration updated: name={}", name);
		return configurationMapper.toResponse(saved);
	}

	/** The decimals of the amounts and rates in responses: the user's settings or the defaults. */
	public Decimals decimals() {
		Map<String, Integer> decimals = new HashMap<>(MAX_DECIMALS);
		for (Configuration configuration : configurationRepository.findByUserIdOrderByName(currentUser.id())) {
			if (MAX_DECIMALS.containsKey(configuration.getName())) {
				decimals.put(configuration.getName(), Integer.valueOf(configuration.getValue()));
			}
		}
		return new Decimals(decimals.get(AMOUNT_DECIMALS), decimals.get(RATE_DECIMALS));
	}

	/**
	 * The user's base currency, for the features that convert amounts (transactions, budgets).
	 *
	 * @throws BusinessRuleException {@code configuration.baseCurrencyMissing} (422) if the user
	 *                               hasn't set it yet
	 */
	public Currency baseCurrency() {
		String code = configurationRepository.findByUserIdAndName(currentUser.id(), BASE_CURRENCY)
				.map(Configuration::getValue)
				.orElseThrow(() -> new BusinessRuleException("configuration.baseCurrencyMissing",
						"The base currency is not set yet", Map.of()));
		// The code was checked when it was saved, and currencies are never deleted.
		return currencyRepository.findByCode(code)
				.orElseThrow(() -> new IllegalStateException("Stored base currency not found: " + code));
	}

	private static void checkKnown(String name) {
		if (!BASE_CURRENCY.equals(name) && !MAX_DECIMALS.containsKey(name)) {
			throw new BusinessRuleException("configuration.unknown", "Unknown setting: " + name, Map.of("name", name));
		}
	}

	private void checkValue(String name, String value) {
		if (BASE_CURRENCY.equals(name)) {
			if (currencyRepository.findByCode(value).isEmpty()) {
				throw new BusinessRuleException("currency.unknown", "Unknown currency: " + value,
						Map.of("currencyCode", value));
			}
			return;
		}
		int max = MAX_DECIMALS.get(name);
		if (!value.matches("[0-9]") || Integer.parseInt(value) > max) {
			throw new BusinessRuleException("configuration.invalidValue",
					name + " must be a whole number from 0 to " + max, Map.of("name", name, "min", 0, "max", max));
		}
	}

	private static BusinessRuleException alreadySet(String name) {
		return new BusinessRuleException("configuration.alreadySet", "The setting is already set: " + name,
				Map.of("name", name));
	}
}
