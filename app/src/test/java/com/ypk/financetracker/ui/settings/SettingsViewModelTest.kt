package com.ypk.financetracker.ui.settings

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ImportSummary
import com.ypk.financetracker.domain.model.PinThrottlePolicy
import com.ypk.financetracker.domain.model.PinThrottleState
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.domain.repository.BackupRepository
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.domain.usecase.backup.EraseAllData
import com.ypk.financetracker.domain.usecase.backup.ExportBackup
import com.ypk.financetracker.domain.usecase.backup.ImportBackup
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
class SettingsViewModelTest {

    @AfterEach
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `enabling biometrics requires successful current PIN verification`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(verifyResult = true)
        val viewModel = createViewModel(repository)
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        runCurrent()

        viewModel.setBiometric(true)
        runCurrent()

        assertTrue(viewModel.uiState.value.showEnableBiometric)
        assertEquals(0, repository.setBiometricCalls)

        val pin = "123456".toCharArray()
        viewModel.confirmEnableBiometric(pin)
        runCurrent()

        assertTrue(repository.biometricEnabled.value)
        assertEquals(1, repository.verifyCalls)
        assertEquals(1, repository.clearThrottleCalls)
        assertFalse(viewModel.uiState.value.showEnableBiometric)
        assertTrue(pin.all { it == '\u0000' })
        collection.cancel()
    }

    @Test
    fun `incorrect biometric confirmation records shared throttle and stays disabled`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(verifyResult = false)
        val viewModel = createViewModel(repository)
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        runCurrent()

        viewModel.setBiometric(true)
        runCurrent()
        viewModel.confirmEnableBiometric("654321".toCharArray())
        runCurrent()

        assertFalse(repository.biometricEnabled.value)
        assertEquals(1, repository.recordFailedAttemptCalls)
        assertTrue(viewModel.uiState.value.showEnableBiometric)
        collection.cancel()
    }

    @Test
    fun `disabling biometrics does not require PIN confirmation`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeSettingsRepository(
            verifyResult = false,
            initialBiometricEnabled = true,
        )
        val viewModel = createViewModel(repository)

        viewModel.setBiometric(false)
        runCurrent()

        assertFalse(repository.biometricEnabled.value)
        assertEquals(0, repository.verifyCalls)
    }

    private fun createViewModel(repository: SettingsRepository): SettingsViewModel {
        val backupRepository = UnusedBackupRepository()
        return SettingsViewModel(
            settingsRepository = repository,
            exportBackup = ExportBackup(backupRepository),
            importBackup = ImportBackup(backupRepository),
            eraseAllData = EraseAllData(backupRepository),
        )
    }

    private class FakeSettingsRepository(
        private val verifyResult: Boolean,
        initialBiometricEnabled: Boolean = false,
    ) : SettingsRepository {
        override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.SYSTEM)
        override val lockEnabled: Flow<Boolean> = MutableStateFlow(true)
        override val biometricEnabled = MutableStateFlow(initialBiometricEnabled)
        override val hasPin: Flow<Boolean> = MutableStateFlow(true)

        var throttleState = PinThrottleState()
        var setBiometricCalls = 0
        var verifyCalls = 0
        var recordFailedAttemptCalls = 0
        var clearThrottleCalls = 0

        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setLockEnabled(enabled: Boolean) = Unit

        override suspend fun setBiometricEnabled(enabled: Boolean) {
            setBiometricCalls += 1
            biometricEnabled.value = enabled
        }

        override suspend fun setPin(pin: CharArray): Result<Unit> = Result.Success(Unit)

        override suspend fun verifyPin(pin: CharArray): Boolean {
            verifyCalls += 1
            return verifyResult
        }

        override suspend fun clearPin(): Result<Unit> = Result.Success(Unit)
        override suspend fun hasPinStored(): Boolean = true

        override suspend fun getPinThrottleState(nowEpochMillis: Long): PinThrottleState =
            throttleState

        override suspend fun recordFailedPinAttempt(nowEpochMillis: Long): PinThrottleState {
            recordFailedAttemptCalls += 1
            throttleState = PinThrottlePolicy.afterFailedAttempt(throttleState, nowEpochMillis)
            return throttleState
        }

        override suspend fun clearPinThrottle() {
            clearThrottleCalls += 1
            throttleState = PinThrottleState()
        }
    }

    private class UnusedBackupRepository : BackupRepository {
        override suspend fun export(
            targetUri: String,
            passphrase: String?,
            appVersion: String,
        ): Result<Unit> = error("Not used")

        override suspend fun import(
            sourceUri: String,
            mode: ImportMode,
            passphrase: String?,
        ): Result<ImportSummary> = error("Not used")

        override suspend fun eraseAll(): Result<Unit> = error("Not used")
    }
}
