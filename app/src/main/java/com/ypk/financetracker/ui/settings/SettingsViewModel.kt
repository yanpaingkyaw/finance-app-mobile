package com.ypk.financetracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.BuildConfig
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.domain.usecase.backup.EraseAllData
import com.ypk.financetracker.domain.usecase.backup.ExportBackup
import com.ypk.financetracker.domain.usecase.backup.ImportBackup
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.common.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val hasPin: Boolean = false,
    val showEnablePin: Boolean = false,
    val showDisablePin: Boolean = false,
    val showChangePin: Boolean = false,
    val showEnableBiometric: Boolean = false,
    val showExport: Boolean = false,
    val showImport: Boolean = false,
    val showErase: Boolean = false,
    val eraseConfirmText: String = "",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val schemaVersion: Int = 1,
    val isBusy: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val exportBackup: ExportBackup,
    private val importBackup: ImportBackup,
    private val eraseAllData: EraseAllData,
) : ViewModel() {

    private val showEnablePin = MutableStateFlow(false)
    private val showDisablePin = MutableStateFlow(false)
    private val showChangePin = MutableStateFlow(false)
    private val showEnableBiometric = MutableStateFlow(false)
    private val showExport = MutableStateFlow(false)
    private val showImport = MutableStateFlow(false)
    private val showErase = MutableStateFlow(false)
    private val eraseConfirmText = MutableStateFlow("")
    private val isBusy = MutableStateFlow(false)

    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private val dialogState = combine(
        showEnablePin,
        showDisablePin,
        showChangePin,
        showExport,
        showImport,
    ) { enable, disable, change, export, importDialog ->
        DialogFlags(
            showEnablePin = enable,
            showDisablePin = disable,
            showChangePin = change,
            showExport = export,
            showImport = importDialog,
        )
    }.let { flagsFlow ->
        combine(
            flagsFlow,
            showEnableBiometric,
            showErase,
            eraseConfirmText,
            isBusy,
        ) { flags, enableBiometric, erase, eraseText, busy ->
            flags.copy(
                showEnableBiometric = enableBiometric,
                showErase = erase,
                eraseConfirmText = eraseText,
                isBusy = busy,
            )
        }
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.themeMode,
        settingsRepository.lockEnabled,
        settingsRepository.biometricEnabled,
        settingsRepository.hasPin,
        dialogState,
    ) { theme, lock, biometric, hasPin, dialogs ->
        SettingsUiState(
            themeMode = theme,
            lockEnabled = lock,
            biometricEnabled = biometric,
            hasPin = hasPin,
            showEnablePin = dialogs.showEnablePin,
            showDisablePin = dialogs.showDisablePin,
            showChangePin = dialogs.showChangePin,
            showEnableBiometric = dialogs.showEnableBiometric,
            showExport = dialogs.showExport,
            showImport = dialogs.showImport,
            showErase = dialogs.showErase,
            eraseConfirmText = dialogs.eraseConfirmText,
            isBusy = dialogs.isBusy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun openEnablePin() {
        showEnablePin.value = true
    }

    fun openDisablePin() {
        showDisablePin.value = true
    }

    fun openChangePin() {
        showChangePin.value = true
    }

    fun openExport() {
        showExport.value = true
    }

    fun openImport() {
        showImport.value = true
    }

    fun openErase() {
        eraseConfirmText.value = ""
        showErase.value = true
    }

    fun dismissDialogs() {
        showEnablePin.value = false
        showDisablePin.value = false
        showChangePin.value = false
        showEnableBiometric.value = false
        showExport.value = false
        showImport.value = false
        showErase.value = false
    }

    fun setEraseConfirmText(text: String) {
        eraseConfirmText.value = text
    }

    fun enablePin(pin: CharArray, confirm: CharArray) {
        viewModelScope.launch {
            if (!isValidPin(pin)) {
                eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_pin_length)))
                pin.fill('\u0000')
                confirm.fill('\u0000')
                return@launch
            }
            if (!pin.contentEquals(confirm)) {
                eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_pin_mismatch)))
                pin.fill('\u0000')
                confirm.fill('\u0000')
                return@launch
            }
            when (val result = settingsRepository.setPin(pin)) {
                is Result.Success -> {
                    showEnablePin.value = false
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_lock_enabled)))
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            pin.fill('\u0000')
            confirm.fill('\u0000')
        }
    }

    fun disablePin(pin: CharArray) {
        viewModelScope.launch {
            val verificationError = verifyPinWithThrottle(pin)
            if (verificationError != null) {
                eventsChannel.send(UiEvent.Snackbar(verificationError))
                pin.fill('\u0000')
                return@launch
            }
            when (val result = settingsRepository.clearPin()) {
                is Result.Success -> {
                    showDisablePin.value = false
                    eventsChannel.send(
                        UiEvent.Snackbar(UiText.Resource(R.string.settings_lock_disabled)),
                    )
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            pin.fill('\u0000')
        }
    }

    fun changePin(current: CharArray, next: CharArray, confirm: CharArray) {
        viewModelScope.launch {
            val verificationError = verifyPinWithThrottle(current)
            if (verificationError != null) {
                eventsChannel.send(UiEvent.Snackbar(verificationError))
                current.fill('\u0000')
                next.fill('\u0000')
                confirm.fill('\u0000')
                return@launch
            }
            if (!isValidPin(next)) {
                eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_pin_length)))
                current.fill('\u0000')
                next.fill('\u0000')
                confirm.fill('\u0000')
                return@launch
            }
            if (!next.contentEquals(confirm)) {
                eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_pin_mismatch)))
                current.fill('\u0000')
                next.fill('\u0000')
                confirm.fill('\u0000')
                return@launch
            }
            when (val result = settingsRepository.setPin(next)) {
                is Result.Success -> {
                    showChangePin.value = false
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_pin_changed)))
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            current.fill('\u0000')
            next.fill('\u0000')
            confirm.fill('\u0000')
        }
    }

    fun setBiometric(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                showEnableBiometric.value = false
                settingsRepository.setBiometricEnabled(false)
                return@launch
            }
            if (!uiState.value.lockEnabled || !settingsRepository.hasPinStored()) {
                eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_biometric_needs_lock)))
                return@launch
            }
            showEnableBiometric.value = true
        }
    }

    fun confirmEnableBiometric(pin: CharArray) {
        viewModelScope.launch {
            val verificationError = verifyPinWithThrottle(pin)
            if (verificationError != null) {
                eventsChannel.send(UiEvent.Snackbar(verificationError))
                return@launch
            }
            settingsRepository.setBiometricEnabled(true)
            showEnableBiometric.value = false
            eventsChannel.send(
                UiEvent.Snackbar(UiText.Resource(R.string.settings_biometric_enabled)),
            )
        }
    }

    fun export(uri: String, passphrase: String?) {
        viewModelScope.launch {
            isBusy.value = true
            when (
                val result = exportBackup(
                    targetUri = uri,
                    passphrase = passphrase?.ifBlank { null },
                    appVersion = BuildConfig.VERSION_NAME,
                )
            ) {
                is Result.Success -> {
                    showExport.value = false
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_export_done)))
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            isBusy.value = false
        }
    }

    fun import(uri: String, mode: ImportMode, passphrase: String?) {
        viewModelScope.launch {
            isBusy.value = true
            when (
                val result = importBackup(
                    sourceUri = uri,
                    mode = mode,
                    passphrase = passphrase?.ifBlank { null },
                )
            ) {
                is Result.Success -> {
                    showImport.value = false
                    eventsChannel.send(
                        UiEvent.Snackbar(
                            UiText.Resource(
                                R.string.settings_import_done,
                                listOf(
                                    result.value.categoriesInserted,
                                    result.value.transactionsInserted,
                                ),
                            ),
                        ),
                    )
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            isBusy.value = false
        }
    }

    fun erase(pin: CharArray? = null) {
        if (eraseConfirmText.value != "DELETE") return
        viewModelScope.launch {
            if (settingsRepository.hasPinStored()) {
                val suppliedPin = pin ?: return@launch
                val verificationError = verifyPinWithThrottle(suppliedPin)
                if (verificationError != null) {
                    suppliedPin.fill('\u0000')
                    eventsChannel.send(UiEvent.Snackbar(verificationError))
                    return@launch
                }
                suppliedPin.fill('\u0000')
            } else {
                pin?.fill('\u0000')
            }
            isBusy.value = true
            when (val result = eraseAllData()) {
                is Result.Success -> {
                    showErase.value = false
                    eraseConfirmText.value = ""
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.settings_erase_done)))
                }
                is Result.Failure -> eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
            }
            isBusy.value = false
        }
    }

    /** Returns null on success or the user-facing throttle/authentication error on failure. */
    private suspend fun verifyPinWithThrottle(pin: CharArray): UiText? {
        try {
            val now = System.currentTimeMillis()
            val current = settingsRepository.getPinThrottleState(now)
            val remaining = current.remainingSeconds(now)
            if (remaining > 0) {
                return UiText.Resource(R.string.lock_cooldown, listOf(remaining))
            }
            if (!settingsRepository.verifyPin(pin)) {
                val updated = settingsRepository.recordFailedPinAttempt(System.currentTimeMillis())
                val updatedRemaining = updated.remainingSeconds(System.currentTimeMillis())
                return if (updatedRemaining > 0) {
                    UiText.Resource(R.string.lock_cooldown, listOf(updatedRemaining))
                } else {
                    UiText.Resource(R.string.settings_pin_incorrect)
                }
            }
            settingsRepository.clearPinThrottle()
            return null
        } finally {
            pin.fill('\u0000')
        }
    }

    companion object {
        fun isValidPin(pin: CharArray): Boolean =
            pin.size == 6 && pin.all { it in '0'..'9' }
    }

    private data class DialogFlags(
        val showEnablePin: Boolean = false,
        val showDisablePin: Boolean = false,
        val showChangePin: Boolean = false,
        val showEnableBiometric: Boolean = false,
        val showExport: Boolean = false,
        val showImport: Boolean = false,
        val showErase: Boolean = false,
        val eraseConfirmText: String = "",
        val isBusy: Boolean = false,
    )
}
