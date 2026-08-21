package com.ypk.financetracker.domain.usecase.report

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.MonthlyReport
import com.ypk.financetracker.domain.repository.ReportRepository
import com.ypk.financetracker.domain.util.MAX_REPORT_MONTHS
import com.ypk.financetracker.domain.util.monthsInclusive
import java.time.YearMonth

class GenerateMonthlyReport(
    private val reportRepository: ReportRepository,
) {
    suspend operator fun invoke(from: YearMonth, to: YearMonth): Result<MonthlyReport> {
        val count = monthsInclusive(from, to)
            ?: return Result.Failure(DomainError.InvalidMonthRange)
        if (count > MAX_REPORT_MONTHS) {
            return Result.Failure(DomainError.MonthRangeTooLarge)
        }
        return reportRepository.generateMonthlyReport(from, to)
    }
}
