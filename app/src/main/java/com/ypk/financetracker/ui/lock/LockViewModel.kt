package com.ypk.financetracker.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.ui.common.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.min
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

    private val pinDigits = StringBuilder()
    private val pinLength = MutableStateFlow(0)
    private val cooldownRemainingSeconds = MutableStateFlow(0)
    private val errorMessage = MutableStateFlow<UiText?>(null)
    private val isVerifying = MutableStateFlow(false)

    private var consecutiveFailures = 0
    private var cooldownJob: Job? = null
    private var pendingUnlock: (() -> Unit)? = null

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
        initialValue = LockUiState(),
    )

    fun bindUnlockHandler(onUnlocked: () -> Unit) {
        pendingUnlock = onUnlocked
    }

    fun onDigit(digit: Int) {
        if (digit !in 0..9) return
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (pinDigits.length >= MAX_PIN_LENGTH) return

        errorMessage.value = null
        pinDigits.append(digit)
        pinLength.value = pinDigits.length

        // Fixed-length PIN: auto-submit once all digits are entered.
        if (pinDigits.length == MAX_PIN_LENGTH) {
            submitPin()
        }
    }

    fun onBackspace() {
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (pinDigits.isEmpty()) return
        pinDigits.deleteCharAt(pinDigits.lastIndex)
        pinLength.value = pinDigits.length
        errorMessage.value = null
    }

    fun submitPin() {
        if (cooldownRemainingSeconds.value > 0 || isVerifying.value) return
        if (pinDigits.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return
        viewModelScope.launch { verifyEnteredPin() }
    }

    fun onBiometricSuccess() {
        consecutiveFailures = 0
        cooldownJob?.cancel()
        cooldownRemainingSeconds.value = 0
        clearPin()
        errorMessage.value = null
        pendingUnlock?.invoke()
    }

    private suspend fun verifyEnteredPin() {
        if (cooldownRemainingSeconds.value > 0) return
        if (pinDigits.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return

        val candidate = pinDigits.toString().toCharArray()
        isVerifying.value = true
        try {
            val ok = settingsRepository.verifyPin(candidate)
            if (ok) {
                consecutiveFailures = 0
                clearPin()
                errorMessage.value = null
                pendingUnlock?.invoke()
            } else {
                registerFailedAttempt()
            }
        } finally {
            candidate.fill('\u0000')
            isVerifying.value = false
        }
    }

    private fun registerFailedAttempt() {
        // FR-L-6: never wipe data — cooldown only.
        consecutiveFailures += 1
        clearPin()
        errorMessage.value = UiText.Resource(R.string.lock_wrong_pin)

        if (consecutiveFailures % FAILURES_PER_COOLDOWN_GROUP == 0) {
            val group = consecutiveFailures / FAILURES_PER_COOLDOWN_GROUP
            startCooldown(cooldownSecondsForGroup(group))
        }
    }

    private fun startCooldown(seconds: Long) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            var remaining = seconds.toInt()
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
        pinDigits.clear()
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
        const val FAILURES_PER_COOLDOWN_GROUP = 5
        private const val INITIAL_COOLDOWN_SECONDS = 30L
        private const val MAX_COOLDOWN_SECONDS = 15L * 60L

        /** Group 1 → 30s, group 2 → 60s, … capped at 15 minutes. */
        fun cooldownSecondsForGroup(group: Int): Long {
            require(group >= 1)
            val raw = INITIAL_COOLDOWN_SECONDS shl (group - 1)
            return min(raw, MAX_COOLDOWN_SECONDS)
        }
    }
}
