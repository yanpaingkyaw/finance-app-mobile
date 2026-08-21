package com.ypk.financetracker.data.local.dao

/**
 * Aggregated expense spend for a single category within a month range.
 */
data class CategorySpendRow(
    val categoryId: String,
    val spentMinor: Long,
)

/**
 * Aggregated transaction totals grouped by type (`INCOME` / `EXPENSE`).
 */
data class TypeTotalRow(
    val type: String,
    val totalMinor: Long,
)
