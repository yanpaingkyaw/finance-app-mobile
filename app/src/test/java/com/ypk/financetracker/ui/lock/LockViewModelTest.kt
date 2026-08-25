package com.ypk.financetracker.ui.lock

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.PinThrottlePolicy
import com.ypk.financetracker.domain.model.PinThrottleState
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LockViewModelTest {

    @AfterEach
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `restores persisted cooldown before enabling PIN input`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(
            restoredState = { now ->
                PinThrottleState(failedAttempts = 5, cooldownUntilEpochMillis = now + 30_000L)
            },
        )
        val viewModel = LockViewModel(repository)
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        runCurrent()

        assertFalse(viewModel.uiState.value.isVerifying)
        assertTrue(viewModel.uiState.value.isInCooldown)
        assertFalse(viewModel.uiState.value.canSubmit)
        collection.cancel()
    }

    @Test
    fun `failed PIN is persisted through repository before returning to input`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(verifyResult = false)
        val viewModel = LockViewModel(repository)
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        runCurrent()

        repeat(6) { viewModel.onDigit(it + 1) }
        runCurrent()

        assertEquals(1, repository.recordFailedAttemptCalls)
        assertEquals(1, repository.throttleState.failedAttempts)
        assertEquals(0, viewModel.uiState.value.pinLength)
        collection.cancel()
    }

    @Test
    fun `successful PIN clears persisted failures and unlocks`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(verifyResult = true)
        repository.throttleState = PinThrottleState(failedAttempts = 4)
        val viewModel = LockViewModel(repository)
        var unlocked = false
        viewModel.bindUnlockHandler { unlocked = true }
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        runCurrent()

        repeat(6) { viewModel.onDigit(it + 1) }
        runCurrent()

        assertTrue(unlocked)
        assertEquals(PinThrottleState(), repository.throttleState)
        collection.cancel()
    }

    private class FakeSettingsRepository(
        private val verifyResult: Boolean = false,
        private val restoredState: ((Long) -> PinThrottleState)? = null,
    ) : SettingsRepository {
        override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.SYSTEM)
        override val lockEnabled: Flow<Boolean> = MutableStateFlow(true)
        override val biometricEnabled: Flow<Boolean> = MutableStateFlow(false)
        override val hasPin: Flow<Boolean> = MutableStateFlow(true)

        var throttleState = PinThrottleState()
        var recordFailedAttemptCalls = 0

        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setLockEnabled(enabled: Boolean) = Unit
        override suspend fun setBiometricEnabled(enabled: Boolean) = Unit
        override suspend fun setPin(pin: CharArray): Result<Unit> = Result.Success(Unit)
        override suspend fun verifyPin(pin: CharArray): Boolean = verifyResult
        override suspend fun clearPin(): Result<Unit> = Result.Success(Unit)
        override suspend fun hasPinStored(): Boolean = true

        override suspend fun getPinThrottleState(nowEpochMillis: Long): PinThrottleState =
            restoredState?.invoke(nowEpochMillis) ?: throttleState

        override suspend fun recordFailedPinAttempt(nowEpochMillis: Long): PinThrottleState {
            recordFailedAttemptCalls += 1
            throttleState = PinThrottlePolicy.afterFailedAttempt(throttleState, nowEpochMillis)
            return throttleState
        }

        override suspend fun clearPinThrottle() {
            throttleState = PinThrottleState()
        }
    }
}
