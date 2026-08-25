package com.ypk.financetracker.data.local

import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DateEpochsTest {

    @Test
    fun `backup date parser preserves the local date of a legacy offset timestamp`() {
        val expected = LocalDate.of(2026, 1, 20).toEpochDay()

        assertEquals(expected, DateEpochs.parseBackupDate("2026-01-20T23:30:00-08:00"))
    }

    @Test
    fun `backup date parser rejects values with valid date prefixes and invalid suffixes`() {
        assertThrows(DateTimeParseException::class.java) {
            DateEpochs.parseBackupDate("2026-01-20malicious")
        }
        assertThrows(DateTimeParseException::class.java) {
            DateEpochs.parseBackupDate(" 2026-01-20T12:00:00Z ")
        }
    }
}
