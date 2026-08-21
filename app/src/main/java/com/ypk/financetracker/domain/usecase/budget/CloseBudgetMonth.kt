package com.ypk.financetracker.domain.usecase.budget

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.CloseMonthResult
import com.ypk.financetracker.domain.repository.BudgetRepository
import java.time.YearMonth

class CloseBudgetMonth(
    private val budgetRepository: BudgetRepository,
) {
    suspend operator fun invoke(yearMonth: YearMonth): Result<CloseMonthResult> =
        budgetRepository.closeMonth(yearMonth)
}
