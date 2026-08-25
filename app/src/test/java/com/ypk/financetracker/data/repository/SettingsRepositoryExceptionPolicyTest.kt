package com.ypk.financetracker.data.repository

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsRepositoryExceptionPolicyTest {

    @Test
    fun `cancellation is never converted to a domain failure`() {
        val cancellation = CancellationException("cancelled")

        val thrown = assertThrows(CancellationException::class.java) {
            captureRepositoryFailure { throw cancellation }
        }

        assertSame(cancellation, thrown)
    }

    @Test
    fun `fatal errors are never converted to a domain failure`() {
        val fatal = OutOfMemoryError("fatal")

        val thrown = assertThrows(OutOfMemoryError::class.java) {
            captureRepositoryFailure { throw fatal }
        }

        assertSame(fatal, thrown)
    }

    @Test
    fun `recoverable exception is converted to unexpected domain failure`() {
        val exception = IllegalStateException("failed")

        val result = captureRepositoryFailure { throw exception }

        val failure = result as Result.Failure
        assertSame(exception, (failure.error as DomainError.Unexpected).cause)
    }

    @Test
    fun `PIN presence is published before a settings write can cancel`() {
        val hasPin = MutableStateFlow(false)
        val cancellation = CancellationException("cancelled settings write")

        assertThrows(CancellationException::class.java) {
            mutatePinAndPublish(
                mutatePin = {},
                publishPresence = { hasPin.value = true },
                persistSettings = { throw cancellation },
            )
        }

        assertTrue(hasPin.value)
    }

    @Test
    fun `cleared PIN presence remains published when a settings write fails`() {
        val hasPin = MutableStateFlow(true)

        val result = mutatePinAndPublish(
            mutatePin = {},
            publishPresence = { hasPin.value = false },
            persistSettings = { error("failed settings write") },
        )

        assertFalse(hasPin.value)
        assertTrue(result is Result.Failure)
    }
}
