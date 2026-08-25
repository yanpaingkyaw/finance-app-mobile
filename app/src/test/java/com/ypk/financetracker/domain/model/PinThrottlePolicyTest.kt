package com.ypk.financetracker.domain.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinThrottlePolicyTest {

    @Test
    fun `fifth persisted failure starts a thirty second cooldown`() {
        val now = 1_000_000L
        val updated = PinThrottlePolicy.afterFailedAttempt(
            current = PinThrottleState(failedAttempts = 4),
            nowEpochMillis = now,
        )

        assertEquals(5, updated.failedAttempts)
        assertEquals(now + 30_000L, updated.cooldownUntilEpochMillis)
        assertEquals(30, updated.remainingSeconds(now))
    }

    @Test
    fun `restored deadline retains remaining cooldown after process restart`() {
        val persisted = PinThrottleState(failedAttempts = 5, cooldownUntilEpochMillis = 40_000L)

        assertEquals(15, persisted.remainingSeconds(nowEpochMillis = 25_000L))
        assertEquals(0, persisted.remainingSeconds(nowEpochMillis = 40_000L))
    }

    @Test
    fun `clock rollback and malformed persisted values are defensively bounded`() {
        val now = 10_000L
        val sanitized = PinThrottlePolicy.sanitizePersistedState(
            failedAttempts = Int.MAX_VALUE,
            cooldownUntilEpochMillis = Long.MAX_VALUE,
            nowEpochMillis = now,
        )

        assertEquals(PinThrottlePolicy.MAX_STORED_FAILURES, sanitized.failedAttempts)
        assertEquals(now + 900_000L, sanitized.cooldownUntilEpochMillis)
    }

    @Test
    fun `large cooldown groups cap without shift overflow`() {
        assertEquals(900L, PinThrottlePolicy.cooldownSecondsForGroup(Int.MAX_VALUE))
        assertTrue(PinThrottlePolicy.cooldownSecondsAfterFailure(1_000_000) <= 900L)
    }
}
