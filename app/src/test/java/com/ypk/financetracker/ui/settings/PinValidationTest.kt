package com.ypk.financetracker.ui.settings

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinValidationTest {

    @Test
    fun `only six ASCII digits form a valid keypad PIN`() {
        assertTrue(SettingsViewModel.isValidPin("123456".toCharArray()))
        assertFalse(SettingsViewModel.isValidPin("12345".toCharArray()))
        assertFalse(SettingsViewModel.isValidPin("١٢٣٤٥٦".toCharArray()))
        assertFalse(SettingsViewModel.isValidPin("１２３４５６".toCharArray()))
    }
}
