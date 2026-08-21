package com.ypk.financetracker.data.repository

import androidx.room.withTransaction
import com.ypk.financetracker.data.local.DateEpochs
import com.ypk.financetracker.data.local.FinanceDatabase
import com.ypk.financetracker.data.local.dao.BudgetItemDao
import com.ypk.financetracker.data.local.dao.BudgetMonthDao
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.budget.BudgetMath
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.CategoryReportRow
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.model.MonthlyReport
import com.ypk.financetracker.domain.model.MonthlyReportRow
import com.ypk.financetracker.domain.repository.ReportRepository
import com.ypk.financetracker.domain.util.MAX_REPORT_MONTHS
import com.ypk.financetracker.domain.util.monthsInclusive
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class ReportRepositoryImpl @Inject constructor(
    private val db: FinanceDatabase,
    private val budgetRepository: BudgetRepositoryImpl,
    private val budgetMonthDao: BudgetMonthDao,
    private val budgetItemDao: BudgetItemDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ReportRepository {

    override suspend fun generateMonthlyReport(
        from: YearMonth,
        to: YearMonth,
    ): Result<MonthlyReport> = withContext(ioDispatcher) {
        val monthsCount = monthsInclusive(from, to)
            ?: return@withContext Result.Failure(DomainError.InvalidMonthRange)
        if (monthsCount > MAX_REPORT_MONTHS) {
            return@withContext Result.Failure(DomainError.MonthRangeTooLarge)
        }

        try {
            db.withTransaction {
                ensureMonthRange(from, to)
            }

            val monthRows = mutableListOf<MonthlyReportRow>()
            val plannedTotals = mutableMapOf<String, Long>()
            val spentTotals = mutableMapOf<String, Long>()
            val categoryNames = mutableMapOf<String, String>()

            var cursor = from
            while (!cursor.isAfter(to)) {
                val ym = DateEpochs.yearMonthString(cursor)
                val month = budgetMonthDao.getByYearMonth(ym)
                val (start, end) = DateEpochs.monthEpochRange(cursor)
                val typeTotals = transactionDao.totalsByType(start, end)
                val income = typeTotals.firstOrNull { it.type == CategoryType.INCOME.name }?.totalMinor ?: 0L
                val expense = typeTotals.firstOrNull { it.type == CategoryType.EXPENSE.name }?.totalMinor ?: 0L

                val items = if (month != null) budgetItemDao.getForMonth(month.id) else emptyList()
                val plannedByCategoryId = items.associate { it.categoryId to it.plannedMinor }
                val spendRows = transactionDao.spendByCategory(start, end)
                val spentByCategoryId = spendRows.associate { it.categoryId to it.spentMinor }
                val summary = BudgetMath.summarize(
                    plannedByCategoryId = plannedByCategoryId,
                    spentByCategoryId = spentByCategoryId,
                    carryoverPoolMinor = month?.carryoverPoolMinor ?: 0L,
                )

                monthRows += MonthlyReportRow(
                    yearMonth = cursor,
                    incomeMinor = income,
                    expenseMinor = expense,
                    netMinor = income - expense,
                    totalPlannedMinor = summary.totalPlannedMinor,
                    totalSpentMinor = summary.totalSpentMinor,
                    effectiveDeficitMinor = summary.effectiveDeficitMinor,
                )

                for (item in items) {
                    plannedTotals[item.categoryId] =
                        (plannedTotals[item.categoryId] ?: 0L) + item.plannedMinor
                }
                for (row in spendRows) {
                    spentTotals[row.categoryId] =
                        (spentTotals[row.categoryId] ?: 0L) + row.spentMinor
                }

                cursor = cursor.plusMonths(1)
            }

            val allCategoryIds = (plannedTotals.keys + spentTotals.keys).toSet()
            for (id in allCategoryIds) {
                if (id !in categoryNames) {
                    categoryNames[id] = categoryDao.getById(id)?.name ?: id
                }
            }

            val categoryTotals = allCategoryIds
                .map { id ->
                    CategoryReportRow(
                        categoryId = id,
                        categoryName = categoryNames[id] ?: id,
                        plannedMinor = plannedTotals[id] ?: 0L,
                        spentMinor = spentTotals[id] ?: 0L,
                    )
                }
                .sortedByDescending { it.spentMinor }

            Result.Success(
                MonthlyReport(
                    months = monthRows,
                    categoryTotals = categoryTotals,
                ),
            )
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    /**
     * ADR-005 / FR-R-5: materialize every missing month in ascending chronological order
     * inside a single database transaction.
     */
    private suspend fun ensureMonthRange(from: YearMonth, to: YearMonth) {
        var cursor = from
        while (!cursor.isAfter(to)) {
            budgetRepository.ensureBudgetMonthInternal(cursor)
            cursor = cursor.plusMonths(1)
        }
    }
}
