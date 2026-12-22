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
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.shk.mybudget.entity.Account;

import jakarta.persistence.LockModeType;

/**
 * Account lookups load the currency in the same query, since every response includes it.
 */
public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {

	@EntityGraph(attributePaths = "currency")
	Optional<Account> findByIdAndUserId(Long id, UUID userId);

	/**
	 * The account, locked until the transaction ends: two imports into it run one after the other, so
	 * the second one sees what the first one saved.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT a FROM Account a WHERE a.id = :id AND a.userId = :userId")
	Optional<Account> findAndLock(@Param("id") Long id, @Param("userId") UUID userId);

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
		List<Specification<Account>> filters = new ArrayList<>();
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

	/**
	 * The newest exchange rate (to the base currency) the user recorded for each currency of their
	 * accounts: the latest transaction by date, then id. Rates of {@code 0} (transfers between two
	 * accounts outside the base currency) and {@code PROJECTED} transactions (a guess) are left
	 * out. A currency without such a transaction is not returned.
	 */
	@Query(value = """
			SELECT DISTINCT ON (a.currency_id) a.currency_id AS currencyId, t.exchange_rate AS rate
			FROM mybudget.transaction t
			JOIN mybudget.account a ON a.id = t.account_id
			WHERE a.user_id = :userId
			  AND t.exchange_rate > 0
			  AND t.status <> 'PROJECTED'
			ORDER BY a.currency_id, t.date DESC, t.id DESC
			""", nativeQuery = true)
	List<CurrencyRate> findLatestRates(@Param("userId") UUID userId);
}
