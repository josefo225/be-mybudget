package com.shk.mybudget.dto.response;

/**
 * Result of an import.
 *
 * @param created transactions created
 * @param matched existing transactions reconciled
 * @param skipped rows that were already imported
 */
public record ImportResponse(int created, int matched, int skipped) {
}
