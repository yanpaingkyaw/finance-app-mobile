package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.PinThrottleState
import com.ypk.financetracker.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val themeMode: Flow<ThemeMode>
    val lockEnabled: Flow<Boolean>
    val biometricEnabled: Flow<Boolean>
    val hasPin: Flow<Boolean>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setLockEnabled(enabled: Boolean)
    suspend fun setBiometricEnabled(enabled: Boolean)

    suspend fun setPin(pin: CharArray): Result<Unit>
    suspend fun verifyPin(pin: CharArray): Boolean
    suspend fun clearPin(): Result<Unit>
    suspend fun hasPinStored(): Boolean

    suspend fun getPinThrottleState(nowEpochMillis: Long): PinThrottleState
    suspend fun recordFailedPinAttempt(nowEpochMillis: Long): PinThrottleState
    suspend fun clearPinThrottle()
}
