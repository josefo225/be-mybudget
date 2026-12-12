package com.shk.mybudget.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.shk.mybudget.entity.Category;

public interface CategoryRepository extends JpaRepository<Category, Long> {

	Optional<Category> findByIdAndUserId(Long id, UUID userId);

	/**
	 * All the user's categories, open and closed. A user has few categories, so the tree and its
	 * rules (parents, descendants, sibling names) are worked out in memory from this one query.
	 */
	List<Category> findByUserId(UUID userId);
}
