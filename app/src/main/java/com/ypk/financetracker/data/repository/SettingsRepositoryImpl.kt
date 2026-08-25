package com.ypk.financetracker.data.repository

import com.ypk.financetracker.data.prefs.SettingsDataStore
import com.ypk.financetracker.data.security.PinStore
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.PinThrottleState
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val pinStore: PinStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {

    override val themeMode: Flow<ThemeMode> = settingsDataStore.themeMode

    override val lockEnabled: Flow<Boolean> = settingsDataStore.lockEnabled

    override val biometricEnabled: Flow<Boolean> = settingsDataStore.biometricEnabled

    private val hasPinState = MutableStateFlow(pinStore.hasPin())
    override val hasPin: Flow<Boolean> = hasPinState.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        withContext(ioDispatcher) {
            settingsDataStore.setThemeMode(mode)
        }
    }

    override suspend fun setLockEnabled(enabled: Boolean) {
        withContext(ioDispatcher) {
            if (!enabled) {
                settingsDataStore.setBiometricEnabled(false)
            }
            settingsDataStore.setLockEnabled(enabled)
        }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        withContext(ioDispatcher) {
            settingsDataStore.setBiometricEnabled(enabled)
        }
    }

    override suspend fun setPin(pin: CharArray): Result<Unit> = withContext(ioDispatcher) {
        try {
            if (pin.size != 6 || pin.any { it !in '0'..'9' }) {
                return@withContext Result.Failure(
                    DomainError.Validation(
                        field = "pin",
                        reason = "PIN must be 6 digits",
                    ),
                )
            }
            mutatePinAndPublish(
                mutatePin = { pinStore.setPin(pin.copyOf()) },
                publishPresence = { hasPinState.value = true },
                persistSettings = {
                    settingsDataStore.setBiometricEnabled(false)
                    settingsDataStore.setLockEnabled(true)
                },
            )
        } finally {
            pin.fill('\u0000')
        }
    }

    override suspend fun verifyPin(pin: CharArray): Boolean = withContext(ioDispatcher) {
        try {
            pinStore.verifyPin(pin.copyOf())
        } finally {
            pin.fill('\u0000')
        }
    }

    override suspend fun clearPin(): Result<Unit> = withContext(ioDispatcher) {
        mutatePinAndPublish(
            mutatePin = pinStore::clearPin,
            publishPresence = { hasPinState.value = false },
            persistSettings = {
                settingsDataStore.setBiometricEnabled(false)
                settingsDataStore.setLockEnabled(false)
            },
        )
    }

    override suspend fun hasPinStored(): Boolean = withContext(ioDispatcher) {
        pinStore.hasPin()
    }

    override suspend fun getPinThrottleState(nowEpochMillis: Long): PinThrottleState =
        withContext(ioDispatcher) { pinStore.getThrottleState(nowEpochMillis) }

    override suspend fun recordFailedPinAttempt(nowEpochMillis: Long): PinThrottleState =
        withContext(ioDispatcher) { pinStore.recordFailedAttempt(nowEpochMillis) }

    override suspend fun clearPinThrottle() {
        withContext(ioDispatcher) { pinStore.clearThrottleState() }
    }
}

/** Converts recoverable repository exceptions while preserving structured cancellation and errors. */
internal inline fun captureRepositoryFailure(block: () -> Unit): Result<Unit> = try {
    block()
    Result.Success(Unit)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (exception: Exception) {
    Result.Failure(DomainError.Unexpected(exception))
}

/** Publishes secure PIN presence before a later suspendable settings write can fail or cancel. */
internal inline fun mutatePinAndPublish(
    mutatePin: () -> Unit,
    publishPresence: () -> Unit,
    persistSettings: () -> Unit,
): Result<Unit> = captureRepositoryFailure {
    mutatePin()
    publishPresence()
    persistSettings()
}
