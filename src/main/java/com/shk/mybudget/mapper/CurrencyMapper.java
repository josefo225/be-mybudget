package com.shk.mybudget.mapper;

import java.util.List;

import org.mapstruct.Mapper;

import com.shk.mybudget.dto.response.CurrencyResponse;
import com.shk.mybudget.entity.Currency;

@Mapper
public interface CurrencyMapper {

	CurrencyResponse toResponse(Currency currency);

	List<CurrencyResponse> toResponses(List<Currency> currencies);
}
