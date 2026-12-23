package com.shk.mybudget.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.shk.mybudget.entity.Budget;

/**
 * A single budget loads its categories in the same query; in a list they load in batches
 * ({@code default_batch_fetch_size}), since a joined collection can't be paged.
 */
public interface BudgetRepository extends JpaRepository<Budget, Long>, JpaSpecificationExecutor<Budget> {

	@EntityGraph(attributePaths = { "categories.category", "categories.currency" })
	Optional<Budget> findByIdAndUserId(Long id, UUID userId);

	boolean existsByUserIdAndName(UUID userId, String name);

	boolean existsByUserIdAndNameAndIdNot(UUID userId, String name, Long id);

	/**
	 * The user's budgets, with optional filters.
	 *
	 * @param active {@code null} = open and closed
	 * @param name   {@code null} = any; otherwise part of the name, ignoring case and accents
	 */
	default Page<Budget> search(UUID userId, Boolean active, String name, Pageable pageable) {
		List<Specification<Budget>> filters = new ArrayList<>();
		filters.add((root, query, cb) -> cb.equal(root.get("userId"), userId));
		if (active != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("active"), active));
		}
		if (name != null) {
			filters.add(TextSearch.contains("name", name));
		}
		return findAll(Specification.allOf(filters), pageable);
	}

	/**
	 * What the user spent (outflows - inflows) in each category between two dates, both included,
	 * in the base currency. Only the transactions directly in the category: descendants have
	 * their own row. Categories without transactions are not returned. Transfers and initial
	 * balances have no category, so they never count.
	 */
	@Query(value = """
			SELECT t.category_id AS categoryId,
			       SUM(CASE WHEN t.type = 'OUTFLOW' THEN t.amount ELSE -t.amount END * t.exchange_rate) AS spent
			FROM mybudget.transaction t
			JOIN mybudget.account a ON a.id = t.account_id
			WHERE a.user_id = :userId
			  AND t.category_id IS NOT NULL
			  AND t.date BETWEEN :dateFrom AND :dateTo
			  AND (:includeProjected OR t.status <> 'PROJECTED')
			GROUP BY t.category_id
			""", nativeQuery = true)
	List<CategorySpending> findSpending(@Param("userId") UUID userId, @Param("dateFrom") LocalDate dateFrom,
			@Param("dateTo") LocalDate dateTo, @Param("includeProjected") boolean includeProjected);
}
