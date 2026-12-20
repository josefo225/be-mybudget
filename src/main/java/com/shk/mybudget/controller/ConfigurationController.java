package com.shk.mybudget.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.request.ConfigurationUpdateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.service.ConfigurationService;

import jakarta.validation.Valid;

/**
 * The user's settings. Not paged: a user has only a few. The base currency is set once.
 */
@RestController
@RequestMapping("/api/v1/configuration")
public class ConfigurationController {

	private final ConfigurationService configurationService;

	public ConfigurationController(ConfigurationService configurationService) {
		this.configurationService = configurationService;
	}

	@GetMapping
	List<ConfigurationResponse> list() {
		return configurationService.list();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ConfigurationResponse create(@Valid @RequestBody ConfigurationCreateRequest request) {
		return configurationService.create(request);
	}

	@PutMapping("/{name}")
	ConfigurationResponse update(@PathVariable String name, @Valid @RequestBody ConfigurationUpdateRequest request) {
		return configurationService.update(name, request);
	}
}
