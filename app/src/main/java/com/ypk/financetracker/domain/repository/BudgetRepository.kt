package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.CloseMonthResult
import com.ypk.financetracker.domain.model.PlannedItem
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
    /** Materializes the month if missing (FR-B-2 – FR-B-4). */
    suspend fun ensureBudgetMonth(yearMonth: YearMonth): Result<Unit>

    /** Ensures the month exists, then observes the assembled month view. */
    fun observeBudgetMonthView(yearMonth: YearMonth): Flow<BudgetMonthView>

    /** Replaces all plan items for the month atomically (FR-B-5 – FR-B-7). */
    suspend fun savePlan(yearMonth: YearMonth, items: List<PlannedItem>): Result<BudgetMonthView>

    /** Stamps closedAt and materializes the next month (FR-B-8). */
    suspend fun closeMonth(yearMonth: YearMonth): Result<CloseMonthResult>
}
