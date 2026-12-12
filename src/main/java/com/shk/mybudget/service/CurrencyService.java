package com.shk.mybudget.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.mapper.CurrencyMapper;
import com.shk.mybudget.repository.CurrencyRepository;

@Service
@Transactional(readOnly = true)
public class CurrencyService {

	private final CurrencyRepository currencyRepository;
	private final CurrencyMapper currencyMapper;

	public CurrencyService(CurrencyRepository currencyRepository, CurrencyMapper currencyMapper) {
		this.currencyRepository = currencyRepository;
		this.currencyMapper = currencyMapper;
	}

	public List<CurrencyResponse> list() {
		return currencyMapper.toResponses(currencyRepository.findAll(Sort.by("code")));
	}
}
