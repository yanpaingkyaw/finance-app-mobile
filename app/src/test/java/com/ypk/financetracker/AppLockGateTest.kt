package com.ypk.financetracker

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppLockGateTest {

    @Test
    fun `gate remains closed until both persisted states are loaded`() {
        val gate = resolveAppLockGate(lockEnabled = false, hasPin = null)

        assertFalse(gate.ready)
        assertTrue(gate.requiresPin)
    }

    @Test
    fun `stored PIN requires lock and repairs a false setting`() {
        val gate = resolveAppLockGate(lockEnabled = false, hasPin = true)

        assertTrue(gate.ready)
        assertTrue(gate.requiresPin)
        assertEquals(true, gate.repairLockEnabledTo)
    }

    @Test
    fun `missing PIN recovers from an impossible enabled setting`() {
        val gate = resolveAppLockGate(lockEnabled = true, hasPin = false)

        assertTrue(gate.ready)
        assertFalse(gate.requiresPin)
        assertEquals(false, gate.repairLockEnabledTo)
    }

    @Test
    fun `consistent state needs no repair`() {
        assertNull(resolveAppLockGate(lockEnabled = true, hasPin = true).repairLockEnabledTo)
        assertNull(resolveAppLockGate(lockEnabled = false, hasPin = false).repairLockEnabledTo)
    }
}
