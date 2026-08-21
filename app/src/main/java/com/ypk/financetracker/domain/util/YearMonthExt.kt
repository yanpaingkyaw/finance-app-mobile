package com.ypk.financetracker.domain.util

import java.time.YearMonth
import java.time.format.DateTimeParseException

private val YEAR_MONTH_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")

/** Formats as `YYYY-MM` (FR-M-5). */
fun YearMonth.toYearMonthString(): String =
    String.format(java.util.Locale.ROOT, "%04d-%02d", year, monthValue)

/**
 * Parses a `YYYY-MM` string validated against `^\d{4}-(0[1-9]|1[0-2])$`.
 * Returns null when the string is invalid.
 */
fun parseYearMonth(s: String): YearMonth? {
    if (!YEAR_MONTH_REGEX.matches(s)) return null
    return try {
        YearMonth.parse(s)
    } catch (_: DateTimeParseException) {
        null
    }
}

/**
 * Half-open epoch-day range for the month: `[first day, first day of next month)` (FR-M-6).
 */
fun YearMonth.epochDayRange(): Pair<Long, Long> {
    val start = atDay(1).toEpochDay()
    val endExclusive = plusMonths(1).atDay(1).toEpochDay()
    return start to endExclusive
}

/** Inclusive month count between [from] and [to], or null if [from] > [to]. */
fun monthsInclusive(from: YearMonth, to: YearMonth): Long? {
    if (from > to) return null
    return java.time.temporal.ChronoUnit.MONTHS.between(from, to) + 1L
}

const val MAX_REPORT_MONTHS: Int = 24
