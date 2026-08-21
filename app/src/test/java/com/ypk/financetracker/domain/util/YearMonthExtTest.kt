package com.ypk.financetracker.domain.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.YearMonth

class YearMonthExtTest {

    @Test
    fun toYearMonthString() {
        assertEquals("2026-01", YearMonth.of(2026, 1).toYearMonthString())
        assertEquals("2026-12", YearMonth.of(2026, 12).toYearMonthString())
    }

    @Test
    fun parseYearMonth_valid() {
        assertEquals(YearMonth.of(2026, 8), parseYearMonth("2026-08"))
        assertEquals(YearMonth.of(1999, 1), parseYearMonth("1999-01"))
    }

    @Test
    fun parseYearMonth_invalid() {
        assertNull(parseYearMonth("2026-13"))
        assertNull(parseYearMonth("2026-00"))
        assertNull(parseYearMonth("26-08"))
        assertNull(parseYearMonth("2026/08"))
        assertNull(parseYearMonth(""))
        assertNull(parseYearMonth("not-a-month"))
    }

    @Test
    fun epochDayRange_halfOpen() {
        val (start, end) = YearMonth.of(2026, 1).epochDayRange()
        assertEquals(java.time.LocalDate.of(2026, 1, 1).toEpochDay(), start)
        assertEquals(java.time.LocalDate.of(2026, 2, 1).toEpochDay(), end)
        assertEquals(31L, end - start)
    }

    @Test
    fun epochDayRange_leapFebruary() {
        val (start, end) = YearMonth.of(2024, 2).epochDayRange()
        assertEquals(29L, end - start)
    }

    @Test
    fun monthsInclusive() {
        assertEquals(1L, monthsInclusive(YearMonth.of(2026, 1), YearMonth.of(2026, 1)))
        assertEquals(3L, monthsInclusive(YearMonth.of(2026, 1), YearMonth.of(2026, 3)))
        assertEquals(24L, monthsInclusive(YearMonth.of(2025, 1), YearMonth.of(2026, 12)))
        assertNull(monthsInclusive(YearMonth.of(2026, 3), YearMonth.of(2026, 1)))
    }
}
