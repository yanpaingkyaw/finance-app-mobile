package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.MonthlyReport
import java.time.YearMonth

interface ReportRepository {
    /**
     * Materializes every budget month in `[from, to]` (FR-R-5) then builds the report.
     * Callers should validate range size; implementations may also enforce FR-R-1 / FR-R-6.
     */
    suspend fun generateMonthlyReport(from: YearMonth, to: YearMonth): Result<MonthlyReport>
}
