package com.ypk.financetracker.domain.model

import java.time.LocalDate
import java.time.YearMonth

enum class CategoryType {
    INCOME,
    EXPENSE,
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class ImportMode {
    REPLACE,
    MERGE,
}

data class Category(
    val id: String,
    val name: String,
    val type: CategoryType,
    val isSeed: Boolean,
)

data class Transaction(
    val id: String,
    val amountMinor: Long,
    val type: CategoryType,
    val date: LocalDate,
    val note: String?,
    val categoryId: String,
    val categoryName: String,
)

data class BudgetItemView(
    val categoryId: String,
    val categoryName: String,
    val plannedMinor: Long,
    val spentMinor: Long,
    val remainingMinor: Long,
)

data class BudgetSummary(
    val totalPlannedMinor: Long,
    val totalSpentMinor: Long,
    val totalRawRemainingMinor: Long,
    val totalOverspentMinor: Long,
    val totalUnusedMinor: Long,
    val carryoverPoolMinor: Long,
    val carryoverUsedMinor: Long,
    val carryoverRemainingMinor: Long,
    val effectiveDeficitMinor: Long,
)

data class BudgetMonthView(
    val yearMonth: YearMonth,
    val isClosed: Boolean,
    val summary: BudgetSummary,
    val items: List<BudgetItemView>,
)

data class MonthlyReportRow(
    val yearMonth: YearMonth,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val netMinor: Long,
    val totalPlannedMinor: Long,
    val totalSpentMinor: Long,
    val effectiveDeficitMinor: Long,
)

data class CategoryReportRow(
    val categoryId: String,
    val categoryName: String,
    val plannedMinor: Long,
    val spentMinor: Long,
)

data class MonthlyReport(
    val months: List<MonthlyReportRow>,
    val categoryTotals: List<CategoryReportRow>,
)

data class TransactionInput(
    val amountMinor: Long,
    val categoryId: String,
    val date: LocalDate,
    val note: String?,
)

data class TransactionPatch(
    val amountMinor: Long? = null,
    val categoryId: String? = null,
    val date: LocalDate? = null,
    val note: String? = null,
)

data class PlannedItem(
    val categoryId: String,
    val plannedMinor: Long,
)

data class CloseMonthResult(
    val closedYearMonth: YearMonth,
    val nextYearMonth: YearMonth,
    val rolledPoolMinor: Long,
)

data class ImportSummary(
    val categoriesInserted: Int,
    val transactionsInserted: Int,
    val budgetMonthsInserted: Int,
    val budgetItemsInserted: Int,
    val skipped: Int,
)
