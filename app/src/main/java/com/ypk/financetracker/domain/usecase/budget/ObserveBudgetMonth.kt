package com.ypk.financetracker.domain.usecase.budget

import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.repository.BudgetRepository
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

class ObserveBudgetMonth(
    private val budgetRepository: BudgetRepository,
) {
    operator fun invoke(yearMonth: YearMonth): Flow<BudgetMonthView> =
        budgetRepository.observeBudgetMonthView(yearMonth)
}
