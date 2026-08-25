package com.ypk.financetracker.data.local

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal object DateEpochs {

    private val YEAR_MONTH = DateTimeFormatter.ofPattern("yyyy-MM")
    private val LOCAL_DATE = DateTimeFormatter.ISO_LOCAL_DATE

    fun yearMonthString(yearMonth: YearMonth): String = yearMonth.format(YEAR_MONTH)

    fun parseYearMonth(value: String): YearMonth = YearMonth.parse(value, YEAR_MONTH)

    /** Half-open `[start, end)` epoch-day range for [yearMonth] (FR-M-6). */
    fun monthEpochRange(yearMonth: YearMonth): Pair<Long, Long> {
        val start = yearMonth.atDay(1).toEpochDay()
        val end = yearMonth.plusMonths(1).atDay(1).toEpochDay()
        return start to end
    }

    fun formatDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(LOCAL_DATE)

    /**
     * Parses a backup `date` field: plain `YYYY-MM-DD`, or a legacy ISO-8601 timestamp
     * taking the local calendar date (ADR-006).
     */
    fun parseBackupDate(value: String): Long {
        return try {
            LocalDate.parse(value, LOCAL_DATE).toEpochDay()
        } catch (_: DateTimeParseException) {
            // Legacy web timestamps like 2026-01-20T12:00:00.000Z — use local calendar date.
            // Parse the complete value so validation and persistence cannot disagree about
            // arbitrary suffixes, whitespace, or malformed offsets.
            java.time.OffsetDateTime.parse(value).toLocalDate().toEpochDay()
        }
    }

    fun isValidYearMonth(value: String): Boolean =
        value.matches(Regex("""^\d{4}-(0[1-9]|1[0-2])$"""))
}
