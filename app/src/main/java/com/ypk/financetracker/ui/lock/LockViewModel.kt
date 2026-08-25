package com.ypk.financetracker.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.PinThrottlePolicy
import com.ypk.financetracker.domain.model.PinThrottleState
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.ui.common.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LockUiState(
    val pinLength: Int = 0,
    val biometricEnabled: Boolean = false,
    val cooldownRemainingSeconds: Int = 0,
    val errorMessage: UiText? = null,
    val isVerifying: Boolean = false,
) {
    val isInCooldown: Boolean get() = cooldownRemainingSeconds > 0
    val canSubmit: Boolean
        get() = pinLength in LockViewModel.MIN_PIN_LENGTH..LockViewModel.MAX_PIN_LENGTH &&
            !isInCooldown && !isVerifying
}

@HiltViewModel
class LockViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val pinDigits = CharArray(MAX_PIN_LENGTH)
    private var enteredPinLength = 0
    private val pinLength = MutableStateFlow(0)
    private val cooldownRemainingSeconds = MutableStateFlow(0)
    private val errorMessage = MutableStateFlow<UiText?>(null)

    // Fail closed until any cooldown persisted by a previous process is restored.
    private val isVerifying = MutableStateFlow(true)

    private var cooldownJob: Job? = null
    private var pendingUnlock: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            val state = settingsRepository.getPinThrottleState(System.currentTimeMillis())
            if (state.remainingSeconds(System.currentTimeMillis()) > 0) {
                startCooldown(state.cooldownUntilEpochMillis)
            }
            isVerifying.value = false
        }
    }

    val uiState: StateFlow<LockUiState> = combine(
        settingsRepository.biometricEnabled,
        pinLength,
        cooldownRemainingSeconds,
        errorMessage,
        isVerifying,
    ) { biometric, length, cooldown, error, verifying ->
        LockUiState(
            pinLength = length,
            biometricEnabled = biometric,
            cooldownRemainingSeconds = cooldown,
            errorMessage = error,
            isVerifying = verifying,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LockUiState(isVerifying = true),
    )

    fun bindUnlockHandler(onUnlocked: () -> Unit) {
        pendingUnlock = onUnlocked
    }

    fun onDigit(digit: Int) {
        if (digit !in 0..9) return
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (enteredPinLength >= MAX_PIN_LENGTH) return

        errorMessage.value = null
        pinDigits[enteredPinLength] = ('0'.code + digit).toChar()
        enteredPinLength += 1
        pinLength.value = enteredPinLength

        if (enteredPinLength == MAX_PIN_LENGTH) {
            submitPin()
        }
    }

    fun onBackspace() {
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (enteredPinLength == 0) return
        enteredPinLength -= 1
        pinDigits[enteredPinLength] = '\u0000'
        pinLength.value = enteredPinLength
        errorMessage.value = null
    }

    fun submitPin() {
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (enteredPinLength !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return
        viewModelScope.launch { verifyEnteredPin() }
    }

    fun onBiometricSuccess() {
        if (isVerifying.value) return
        isVerifying.value = true
        clearPin()
        viewModelScope.launch {
            settingsRepository.clearPinThrottle()
            cooldownJob?.cancel()
            cooldownRemainingSeconds.value = 0
            errorMessage.value = null
            isVerifying.value = false
            pendingUnlock?.invoke()
        }
    }

    private suspend fun verifyEnteredPin() {
        if (cooldownRemainingSeconds.value > 0) return
        if (enteredPinLength !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return

        // Copy directly from mutable storage, avoiding an intermediate immutable String.
        val candidate = pinDigits.copyOf(enteredPinLength)
        isVerifying.value = true
        try {
            val ok = settingsRepository.verifyPin(candidate)
            if (ok) {
                settingsRepository.clearPinThrottle()
                clearPin()
                errorMessage.value = null
                pendingUnlock?.invoke()
            } else {
                registerFailedAttempt(
                    settingsRepository.recordFailedPinAttempt(System.currentTimeMillis()),
                )
            }
        } finally {
            candidate.fill('\u0000')
            clearPin()
            isVerifying.value = false
        }
    }

    private fun registerFailedAttempt(throttleState: PinThrottleState) {
        // FR-L-6: never wipe data — cooldown only.
        clearPin()
        errorMessage.value = UiText.Resource(R.string.lock_wrong_pin)

        if (throttleState.remainingSeconds(System.currentTimeMillis()) > 0) {
            startCooldown(throttleState.cooldownUntilEpochMillis)
        }
    }

    private fun startCooldown(cooldownUntilEpochMillis: Long) {
        cooldownJob?.cancel()
        val initialRemaining = PinThrottleState(
            cooldownUntilEpochMillis = cooldownUntilEpochMillis,
        ).remainingSeconds(System.currentTimeMillis())
        if (initialRemaining <= 0) return
        cooldownRemainingSeconds.value = initialRemaining
        errorMessage.value = UiText.Resource(R.string.lock_cooldown, listOf(initialRemaining))
        cooldownJob = viewModelScope.launch {
            // Count down locally so moving the wall clock backwards cannot create a long lockout.
            var remaining = initialRemaining
            while (remaining > 0) {
                cooldownRemainingSeconds.value = remaining
                errorMessage.value = UiText.Resource(R.string.lock_cooldown, listOf(remaining))
                delay(1_000)
                remaining -= 1
            }
            cooldownRemainingSeconds.value = 0
            errorMessage.value = null
        }
    }

    private fun clearPin() {
        pinDigits.fill('\u0000')
        enteredPinLength = 0
        pinLength.value = 0
    }

    override fun onCleared() {
        clearPin()
        pendingUnlock = null
        super.onCleared()
    }

    companion object {
        const val MIN_PIN_LENGTH = 6
        const val MAX_PIN_LENGTH = 6
        const val FAILURES_PER_COOLDOWN_GROUP = PinThrottlePolicy.FAILURES_PER_COOLDOWN_GROUP

        fun cooldownSecondsForGroup(group: Int): Long =
            PinThrottlePolicy.cooldownSecondsForGroup(group)
    }
}
