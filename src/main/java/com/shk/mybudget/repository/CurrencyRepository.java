package com.shk.mybudget.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.shk.mybudget.entity.Currency;

public interface CurrencyRepository extends JpaRepository<Currency, Long> {

	Optional<Currency> findByCode(String code);
}
