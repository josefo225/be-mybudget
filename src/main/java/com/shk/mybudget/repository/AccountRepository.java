package com.shk.mybudget.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.shk.mybudget.entity.Account;

/**
 * Account lookups load the currency in the same query, since every response includes it.
 */
public interface AccountRepository extends JpaRepository<Account, Long> {

	@EntityGraph(attributePaths = "currency")
	Optional<Account> findByIdAndUserId(Long id, UUID userId);

	@EntityGraph(attributePaths = "currency")
	Page<Account> findByUserId(UUID userId, Pageable pageable);

	@EntityGraph(attributePaths = "currency")
	Page<Account> findByUserIdAndActive(UUID userId, boolean active, Pageable pageable);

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
