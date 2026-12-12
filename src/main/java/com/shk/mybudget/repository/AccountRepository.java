package com.shk.mybudget.repository;

import java.util.ArrayList;
import java.util.Collection;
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

import com.shk.mybudget.entity.Account;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Account lookups load the currency in the same query, since every response includes it.
 */
public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {

	@EntityGraph(attributePaths = "currency")
	Optional<Account> findByIdAndUserId(Long id, UUID userId);

	@Override
	@EntityGraph(attributePaths = "currency")
	Page<Account> findAll(Specification<Account> specification, Pageable pageable);

	/**
	 * The user's accounts, with optional filters. A Specification (instead of a JPQL
	 * {@code @Query}) keeps {@code unaccent} typed and unknown sort properties a 400.
	 *
	 * @param active {@code null} = open and closed
	 * @param name   {@code null} = any; otherwise part of the name, ignoring case and accents
	 */
	default Page<Account> search(UUID userId, Boolean active, String name, Pageable pageable) {
		return findAll((root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get("userId"), userId));
			if (active != null) {
				predicates.add(cb.equal(root.get("active"), active));
			}
			if (name != null) {
				Expression<String> accountName = cb.function("unaccent", String.class, cb.lower(root.get("name")));
				Expression<String> pattern = cb.function("unaccent", String.class, cb.lower(cb.literal("%" + name + "%")));
				predicates.add(cb.like(accountName, pattern));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		}, pageable);
	}

	/**
	 * Balance (inflows - outflows) of each given account that has transactions. Accounts
	 * without transactions are not returned. With {@code includeProjected = false},
	 * {@code PROJECTED} transactions are left out.
	 */
	@Query(value = """
			SELECT t.account_id AS accountId,
			       SUM(CASE WHEN t.type = 'INFLOW' THEN t.amount ELSE -t.amount END) AS balance
			FROM mybudget.transaction t
			WHERE t.account_id IN (:accountIds)
			  AND (:includeProjected OR t.status <> 'PROJECTED')
			GROUP BY t.account_id
			""", nativeQuery = true)
	List<AccountBalance> findBalances(@Param("accountIds") Collection<Long> accountIds,
			@Param("includeProjected") boolean includeProjected);
}
