package com.shk.mybudget.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.service.CurrencyService;

@RestController
@RequestMapping("/api/v1/currencies")
public class CurrencyController {

	private final CurrencyService currencyService;

	public CurrencyController(CurrencyService currencyService) {
		this.currencyService = currencyService;
	}

	@GetMapping
	List<CurrencyResponse> list() {
		return currencyService.list();
	}
}
