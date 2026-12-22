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

import com.shk.mybudget.entity.RecurringTransaction;

/**
 * Lookups load the account, its currency and the category in the same query, since every
 * response includes them. The user is always checked through the account.
 */
public interface RecurringTransactionRepository
		extends JpaRepository<RecurringTransaction, Long>, JpaSpecificationExecutor<RecurringTransaction> {

	@EntityGraph(attributePaths = { "account.currency", "category" })
	Optional<RecurringTransaction> findByIdAndAccountUserId(Long id, UUID userId);

	@Override
	@EntityGraph(attributePaths = { "account.currency", "category" })
	Page<RecurringTransaction> findAll(Specification<RecurringTransaction> specification, Pageable pageable);

	/**
	 * The user's recurring transactions matching every given filter ({@code null} = any).
	 *
	 * @param description part of the description, ignoring case and accents
	 * @param dueUntil    only those with a next date up to this day (included); finished ones have
	 *                    no next date
	 */
	default Page<RecurringTransaction> search(UUID userId, Boolean active, Long accountId, String description,
			LocalDate dueUntil, Pageable pageable) {
		List<Specification<RecurringTransaction>> filters = new ArrayList<>();
		filters.add((root, query, cb) -> cb.equal(root.get("account").get("userId"), userId));
		if (active != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("active"), active));
		}
		if (accountId != null) {
			filters.add((root, query, cb) -> cb.equal(root.get("account").get("id"), accountId));
		}
		if (description != null) {
			filters.add(TextSearch.contains("description", description));
		}
		if (dueUntil != null) {
			filters.add((root, query, cb) -> cb.and(cb.lessThanOrEqualTo(root.get("nextDate"), dueUntil),
					cb.or(cb.isNull(root.get("endDate")),
							cb.lessThanOrEqualTo(root.<LocalDate>get("nextDate"), root.<LocalDate>get("endDate")))));
		}
		return findAll(Specification.allOf(filters), pageable);
	}
}
