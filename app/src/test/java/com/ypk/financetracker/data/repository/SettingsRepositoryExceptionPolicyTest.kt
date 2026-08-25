package com.ypk.financetracker.data.repository

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import java.util.concurrent.CancellationException
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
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
}
