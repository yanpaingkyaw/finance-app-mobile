package com.ypk.financetracker.domain.model

import kotlin.math.min

/** Persisted app-lock throttling state. */
data class PinThrottleState(
    val failedAttempts: Int = 0,
    val cooldownUntilEpochMillis: Long = 0L,
) {
    fun remainingSeconds(nowEpochMillis: Long): Int {
        val remainingMillis = (cooldownUntilEpochMillis - nowEpochMillis).coerceAtLeast(0L)
        val wholeSeconds = remainingMillis / 1_000L
        val roundedSeconds = wholeSeconds + if (remainingMillis % 1_000L == 0L) 0L else 1L
        return roundedSeconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}

object PinThrottlePolicy {
    const val FAILURES_PER_COOLDOWN_GROUP = 5
    const val MAX_COOLDOWN_SECONDS = 15L * 60L
    const val MAX_STORED_FAILURES = 1_000_000
    private const val INITIAL_COOLDOWN_SECONDS = 30L

    /** Group 1 -> 30s, group 2 -> 60s, ... capped at 15 minutes. */
    fun cooldownSecondsForGroup(group: Int): Long {
        require(group >= 1)
        var seconds = INITIAL_COOLDOWN_SECONDS
        repeat(min(group - 1, 5)) {
            seconds = min(seconds * 2L, MAX_COOLDOWN_SECONDS)
        }
        return seconds
    }

    fun cooldownSecondsAfterFailure(failedAttempts: Int): Long {
        if (failedAttempts <= 0 || failedAttempts % FAILURES_PER_COOLDOWN_GROUP != 0) return 0L
        return cooldownSecondsForGroup(failedAttempts / FAILURES_PER_COOLDOWN_GROUP)
    }

    fun sanitizePersistedState(
        failedAttempts: Int,
        cooldownUntilEpochMillis: Long,
        nowEpochMillis: Long,
    ): PinThrottleState {
        val safeNow = nowEpochMillis.coerceAtLeast(0L)
        val maxDeadline = saturatedAdd(safeNow, MAX_COOLDOWN_SECONDS * 1_000L)
        return PinThrottleState(
            failedAttempts = failedAttempts.coerceIn(0, MAX_STORED_FAILURES),
            cooldownUntilEpochMillis = cooldownUntilEpochMillis
                .coerceAtLeast(0L)
                .coerceAtMost(maxDeadline),
        )
    }

    fun afterFailedAttempt(current: PinThrottleState, nowEpochMillis: Long): PinThrottleState {
        val failedAttempts = if (current.failedAttempts >= MAX_STORED_FAILURES) {
            MAX_STORED_FAILURES
        } else {
            (current.failedAttempts + 1).coerceAtLeast(1)
        }
        val cooldownSeconds = cooldownSecondsAfterFailure(failedAttempts)
        val cooldownUntil = if (cooldownSeconds > 0L) {
            saturatedAdd(nowEpochMillis.coerceAtLeast(0L), cooldownSeconds * 1_000L)
        } else {
            current.cooldownUntilEpochMillis.takeIf { it > nowEpochMillis } ?: 0L
        }
        return PinThrottleState(failedAttempts, cooldownUntil)
    }

    private fun saturatedAdd(a: Long, b: Long): Long =
        if (a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b
}
