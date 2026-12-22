package com.shk.mybudget.repository;

import java.time.LocalDate;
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

import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.entity.TransactionStatus;
import com.shk.mybudget.entity.TransactionType;

/**
 * Lookups load the account, its currency and the category in the same query, since every
 * response includes them. The user is always checked through the account.
 */
public interface TransactionRepository
		extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

	@EntityGraph(attributePaths = { "account.currency", "category" })
	Optional<Transaction> findByIdAndAccountUserId(Long id, UUID userId);

	/** The caller has already checked that the account belongs to the user. */
	@EntityGraph(attributePaths = { "account.currency", "category" })
	Optional<Transaction> findByAccountIdAndIdempotencyKey(Long accountId, UUID idempotencyKey);

	boolean existsByAccountIdAndStatus(Long accountId, TransactionStatus status);

	/**
	 * The account's transactions dated (by the user or by the bank) between two days, both included,
	 * to compare them with a bank file.
	 */
	@EntityGraph(attributePaths = "category")
	@Query("""
			SELECT t FROM Transaction t
			WHERE t.account.id = :accountId
			  AND (t.date BETWEEN :dateFrom AND :dateTo OR t.bankDate BETWEEN :dateFrom AND :dateTo)
			ORDER BY t.id
			""")
	List<Transaction> findToImport(@Param("accountId") Long accountId, @Param("dateFrom") LocalDate dateFrom,
			@Param("dateTo") LocalDate dateTo);

	@Override
	@EntityGraph(attributePaths = { "account.currency", "category" })
	Page<Transaction> findAll(Specification<Transaction> specification, Pageable pageable);

	/**
	 * The user's transactions matching every given filter ({@code null} = any).
	 *
	 * @param categoryIds    any of these categories
	 * @param uncategorized  {@code true} = only those without a category, except {@code INITIAL}
	 *                       ones and transfers (they never have one); {@code false} = any
	 * @param includeInitial {@code false} = without the {@code INITIAL} ones
	 * @param dateFrom       first date, included
	 * @param dateTo         last date, included
	 * @param text           part of the description, the bank description or the bank reference,
	 *                       ignoring case and accents
	 */
	default Page<Transaction> search(UUID userId, Long accountId, Collection<Long> categoryIds,
			boolean uncategorized, boolean includeInitial, TransactionType type, TransactionStatus status,
			LocalDate dateFrom, LocalDate dateTo, String text, Pageable pageable) {
		List<Specification<Transaction>> filters = new ArrayList<>();
		filters.add((root, query, cb) -> cb.equal(root.get("account").get("userId"), userId));
		if (accountId != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("account").get("id"), accountId));
		}
		if (categoryIds != null) {
			filters.add((root, query, cb) -> root.get("category").get("id").in(categoryIds));
		}
		if (uncategorized) {
			filters.add((root, query, cb) -> cb.and(cb.isNull(root.get("category")),
					cb.isNull(root.get("transferTransactionId")),
					cb.notEqual(root.get("status"), TransactionStatus.INITIAL)));
		}
		if (!includeInitial) {
			filters.add((root, query, cb) -> cb.notEqual(root.get("status"), TransactionStatus.INITIAL));
		}
		if (type != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("type"), type));
		}
		if (status != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("status"), status));
		}
		if (dateFrom != null) {
			filters.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("date"), dateFrom));
		}
		if (dateTo != null) {
			filters.add((root, query, cb) -> cb.lessThanOrEqualTo(root.get("date"), dateTo));
		}
		if (text != null) {
			filters.add(Specification.anyOf(TextSearch.contains("description", text),
					TextSearch.contains("bankDescription", text), TextSearch.contains("bankReference", text)));
		}
		return findAll(Specification.allOf(filters), pageable);
	}
}
