package com.ypk.financetracker.data.repository

import androidx.room.withTransaction
import com.ypk.financetracker.data.local.DateEpochs
import com.ypk.financetracker.data.local.FinanceDatabase
import com.ypk.financetracker.data.local.dao.BudgetItemDao
import com.ypk.financetracker.data.local.dao.BudgetMonthDao
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import com.ypk.financetracker.data.local.entity.BudgetItemEntity
import com.ypk.financetracker.data.local.entity.BudgetMonthEntity
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.budget.BudgetMath
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.BudgetItemView
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.BudgetSummary
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.model.CloseMonthResult
import com.ypk.financetracker.domain.model.PlannedItem
import com.ypk.financetracker.domain.repository.BudgetRepository
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.util.Validators
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val db: FinanceDatabase,
    private val budgetMonthDao: BudgetMonthDao,
    private val budgetItemDao: BudgetItemDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val categoryRepository: CategoryRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BudgetRepository {

    override suspend fun ensureBudgetMonth(yearMonth: YearMonth): Result<Unit> =
        withContext(ioDispatcher) {
            try {
                categoryRepository.ensureSeeded()
                db.withTransaction {
                    ensureBudgetMonthInternal(yearMonth)
                }
                Result.Success(Unit)
            } catch (t: Throwable) {
                Result.Failure(DomainError.Unexpected(t))
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeBudgetMonthView(yearMonth: YearMonth): Flow<BudgetMonthView> = flow {
        categoryRepository.ensureSeeded()
        db.withTransaction {
            ensureBudgetMonthInternal(yearMonth)
        }
        emit(Unit)
    }.flatMapLatest {
        val ym = DateEpochs.yearMonthString(yearMonth)
        val (start, end) = DateEpochs.monthEpochRange(yearMonth)
        combine(
            budgetMonthDao.observeByYearMonth(ym),
            categoryDao.observeByType(CategoryType.EXPENSE.name),
            transactionDao.observeSpendByCategory(start, end),
        ) { month, expenseCategories, spendRows ->
            Triple(month, expenseCategories, spendRows)
        }.flatMapLatest { (month, expenseCategories, spendRows) ->
            if (month == null) {
                flow {
                    emit(emptyView(yearMonth))
                }
            } else {
                budgetItemDao.observeForMonth(month.id).map { items ->
                    assembleView(yearMonth, month, expenseCategories, items, spendRows)
                }
            }
        }
    }.flowOn(ioDispatcher).distinctUntilChanged()

    override suspend fun savePlan(
        yearMonth: YearMonth,
        items: List<PlannedItem>,
    ): Result<BudgetMonthView> = withContext(ioDispatcher) {
        try {
            categoryRepository.ensureSeeded()
            // FR-B-5: last-write-wins de-dupe by categoryId
            val deduped = LinkedHashMap<String, PlannedItem>()
            for (item in items) {
                deduped[item.categoryId] = item
            }
            val planned = deduped.values.toList()

            for (item in planned) {
                when (val plannedCheck = Validators.requireNonNegativePlanned(item.plannedMinor)) {
                    is Result.Failure -> return@withContext plannedCheck
                    is Result.Success -> Unit
                }
            }

            db.withTransaction {
                ensureBudgetMonthInternal(yearMonth)
                val month = budgetMonthDao.getByYearMonth(DateEpochs.yearMonthString(yearMonth))
                    ?: error("Budget month missing after ensure")

                for (item in planned) {
                    val category = categoryDao.getById(item.categoryId)
                    if (category == null || category.type != CategoryType.EXPENSE.name) {
                        throw InvalidBudgetCategoryException()
                    }
                }

                val now = System.currentTimeMillis()
                val entities = planned.map { item ->
                    BudgetItemEntity(
                        id = UUID.randomUUID().toString(),
                        budgetMonthId = month.id,
                        categoryId = item.categoryId,
                        plannedMinor = item.plannedMinor,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
                budgetItemDao.replaceAll(month.id, entities)
            }
            Result.Success(loadView(yearMonth))
        } catch (_: InvalidBudgetCategoryException) {
            Result.Failure(DomainError.InvalidBudgetCategory)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    override suspend fun closeMonth(yearMonth: YearMonth): Result<CloseMonthResult> =
        withContext(ioDispatcher) {
            try {
                categoryRepository.ensureSeeded()
                val next = yearMonth.plusMonths(1)
                var rolledPool = 0L
                db.withTransaction {
                    ensureBudgetMonthInternal(yearMonth)
                    val ym = DateEpochs.yearMonthString(yearMonth)
                    val month = budgetMonthDao.getByYearMonth(ym)
                        ?: error("Budget month missing after ensure")
                    val now = System.currentTimeMillis()
                    budgetMonthDao.close(ym, closedAt = now, updatedAt = now)

                    val summary = computeSummary(yearMonth, month)
                    rolledPool = BudgetMath.nextMonthPool(summary)
                    ensureBudgetMonthInternal(next)
                }
                Result.Success(
                    CloseMonthResult(
                        closedYearMonth = yearMonth,
                        nextYearMonth = next,
                        rolledPoolMinor = rolledPool,
                    ),
                )
            } catch (t: Throwable) {
                Result.Failure(DomainError.Unexpected(t))
            }
        }

    /**
     * FR-B-2..4: materialize month inside the caller's transaction.
     * Idempotent via unique `yearMonth` index + insertIgnore / re-read.
     */
    internal suspend fun ensureBudgetMonthInternal(yearMonth: YearMonth) {
        val ym = DateEpochs.yearMonthString(yearMonth)
        val existing = budgetMonthDao.getByYearMonth(ym)
        if (existing != null) return

        val prevYm = DateEpochs.yearMonthString(yearMonth.minusMonths(1))
        val previous = budgetMonthDao.getByYearMonth(prevYm)

        val now = System.currentTimeMillis()
        val carryoverPool: Long
        val itemsToCopy: List<BudgetItemEntity>

        if (previous != null) {
            val prevSummary = computeSummary(yearMonth.minusMonths(1), previous)
            carryoverPool = BudgetMath.nextMonthPool(prevSummary)
            itemsToCopy = budgetItemDao.getForMonth(previous.id)
        } else {
            carryoverPool = 0L
            itemsToCopy = emptyList()
        }

        val month = BudgetMonthEntity(
            id = UUID.randomUUID().toString(),
            yearMonth = ym,
            carryoverPoolMinor = carryoverPool,
            closedAt = null,
            createdAt = now,
            updatedAt = now,
        )
        val inserted = budgetMonthDao.insertIgnore(month)
        if (inserted == -1L) {
            // Concurrent creator won; use their row.
            return
        }

        if (itemsToCopy.isNotEmpty()) {
            val copies = itemsToCopy.map { item ->
                BudgetItemEntity(
                    id = UUID.randomUUID().toString(),
                    budgetMonthId = month.id,
                    categoryId = item.categoryId,
                    plannedMinor = item.plannedMinor,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            budgetItemDao.insertAll(copies)
        }
    }

    private suspend fun loadView(yearMonth: YearMonth): BudgetMonthView {
        val ym = DateEpochs.yearMonthString(yearMonth)
        val month = budgetMonthDao.getByYearMonth(ym)
            ?: return emptyView(yearMonth)
        val expenseCategories = categoryDao.getByType(CategoryType.EXPENSE.name)
        val items = budgetItemDao.getForMonth(month.id)
        val (start, end) = DateEpochs.monthEpochRange(yearMonth)
        val spendRows = transactionDao.spendByCategory(start, end)
        return assembleView(yearMonth, month, expenseCategories, items, spendRows)
    }

    private suspend fun computeSummary(
        yearMonth: YearMonth,
        month: BudgetMonthEntity,
    ): BudgetSummary {
        val items = budgetItemDao.getForMonth(month.id)
        val plannedByCategoryId = items.associate { it.categoryId to it.plannedMinor }
        val (start, end) = DateEpochs.monthEpochRange(yearMonth)
        val spendRows = transactionDao.spendByCategory(start, end)
        val spentByCategoryId = spendRows.associate { it.categoryId to it.spentMinor }
        return BudgetMath.summarize(
            plannedByCategoryId = plannedByCategoryId,
            spentByCategoryId = spentByCategoryId,
            carryoverPoolMinor = month.carryoverPoolMinor,
        )
    }

    private fun assembleView(
        yearMonth: YearMonth,
        month: BudgetMonthEntity,
        expenseCategories: List<com.ypk.financetracker.data.local.entity.CategoryEntity>,
        items: List<BudgetItemEntity>,
        spendRows: List<com.ypk.financetracker.data.local.dao.CategorySpendRow>,
    ): BudgetMonthView {
        val plannedByCategoryId = items.associate { it.categoryId to it.plannedMinor }
        val spentByCategoryId = spendRows.associate { it.categoryId to it.spentMinor }
        val summary = BudgetMath.summarize(
            plannedByCategoryId = plannedByCategoryId,
            spentByCategoryId = spentByCategoryId,
            carryoverPoolMinor = month.carryoverPoolMinor,
        )
        val itemViews = expenseCategories
            .sortedBy { it.name }
            .map { cat ->
                val planned = plannedByCategoryId[cat.id] ?: 0L
                val spent = spentByCategoryId[cat.id] ?: 0L
                BudgetItemView(
                    categoryId = cat.id,
                    categoryName = cat.name,
                    plannedMinor = planned,
                    spentMinor = spent,
                    remainingMinor = planned - spent,
                )
            }
        return BudgetMonthView(
            yearMonth = yearMonth,
            isClosed = month.closedAt != null,
            summary = summary,
            items = itemViews,
        )
    }

    private fun emptyView(yearMonth: YearMonth): BudgetMonthView =
        BudgetMonthView(
            yearMonth = yearMonth,
            isClosed = false,
            summary = BudgetMath.summarize(
                plannedByCategoryId = emptyMap(),
                spentByCategoryId = emptyMap(),
                carryoverPoolMinor = 0L,
            ),
            items = emptyList(),
        )

    private class InvalidBudgetCategoryException : RuntimeException()
}
