package com.shk.mybudget.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.shk.mybudget.entity.Configuration;

public interface ConfigurationRepository extends JpaRepository<Configuration, Long> {

	/** All the user's settings: a few rows, so the list is not paged. */
	List<Configuration> findByUserIdOrderByName(UUID userId);

	Optional<Configuration> findByUserIdAndName(UUID userId, String name);

	boolean existsByUserIdAndName(UUID userId, String name);
}
