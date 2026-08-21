package com.ypk.financetracker.domain.usecase.budget

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.PlannedItem
import com.ypk.financetracker.domain.repository.BudgetRepository
import com.ypk.financetracker.domain.util.Validators
import java.time.YearMonth

class SaveBudgetPlan(
    private val budgetRepository: BudgetRepository,
) {
    suspend operator fun invoke(
        yearMonth: YearMonth,
        items: List<PlannedItem>,
    ): Result<BudgetMonthView> {
        // Last-write-wins de-duplication by categoryId (FR-B-5).
        val deduped = LinkedHashMap<String, PlannedItem>(items.size)
        for (item in items) {
            when (val planned = Validators.requireNonNegativePlanned(item.plannedMinor)) {
                is Result.Failure -> return planned
                is Result.Success -> Unit
            }
            if (item.categoryId.isBlank()) {
                return Result.Failure(DomainError.InvalidBudgetCategory)
            }
            deduped[item.categoryId] = item
        }
        return budgetRepository.savePlan(yearMonth, deduped.values.toList())
    }
}
