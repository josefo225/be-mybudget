package com.shk.mybudget.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;
import com.shk.mybudget.entity.Currency;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.mapper.ConfigurationMapper;
import com.shk.mybudget.repository.ConfigurationRepository;
import com.shk.mybudget.repository.CurrencyRepository;

/**
 * The current user's settings, stored as name/value pairs. Only known names are accepted, and
 * each is set once:
 * <ul>
 * <li>{@code baseCurrency}: ISO 4217 code of an existing currency. Set when the user signs up;
 * there is no default. It can't be changed yet: changing it needs recalculating the exchange
 * rates of the user's transactions (backlog: "Change base currency").</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ConfigurationService {

	public static final String BASE_CURRENCY = "baseCurrency";

	private static final Set<String> KNOWN_NAMES = Set.of(BASE_CURRENCY);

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
		if (!KNOWN_NAMES.contains(name)) {
			throw new BusinessRuleException("configuration.unknown", "Unknown setting: " + name, Map.of("name", name));
		}
		if (configurationRepository.existsByUserIdAndName(currentUser.id(), name)) {
			throw new BusinessRuleException("configuration.alreadySet",
					"The setting is already set and can't be changed: " + name, Map.of("name", name));
		}
		if (BASE_CURRENCY.equals(name) && currencyRepository.findByCode(request.value()).isEmpty()) {
			throw new BusinessRuleException("currency.unknown", "Unknown currency: " + request.value(),
					Map.of("currencyCode", request.value()));
		}
		Configuration configuration = configurationMapper.toEntity(request);
		configuration.setUserId(currentUser.id());
		Configuration saved = configurationRepository.save(configuration);
		log.info("Configuration created: name={}", name);
		return configurationMapper.toResponse(saved);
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
}
