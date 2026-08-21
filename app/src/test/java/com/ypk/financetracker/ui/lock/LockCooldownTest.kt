package com.ypk.financetracker.ui.lock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LockCooldownTest {

    @Test
    fun `cooldown doubles each group and caps at 15 minutes`() {
        assertEquals(30L, LockViewModel.cooldownSecondsForGroup(1))
        assertEquals(60L, LockViewModel.cooldownSecondsForGroup(2))
        assertEquals(120L, LockViewModel.cooldownSecondsForGroup(3))
        assertEquals(240L, LockViewModel.cooldownSecondsForGroup(4))
        assertEquals(480L, LockViewModel.cooldownSecondsForGroup(5))
        assertEquals(900L, LockViewModel.cooldownSecondsForGroup(6))
        assertEquals(900L, LockViewModel.cooldownSecondsForGroup(7))
    }
}
