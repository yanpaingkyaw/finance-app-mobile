package com.ypk.financetracker.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.ui.common.UiEvent
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.collectLatest

@Composable
fun SettingsScreen(
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var exportPassphrase by remember { mutableStateOf("") }
    var importPassphrase by remember { mutableStateOf("") }
    var importMode by remember { mutableStateOf(ImportMode.MERGE) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<Pair<ImportMode, String?>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.export(uri.toString(), pendingExportPassphrase)
        }
        pendingExportPassphrase = null
        exportPassphrase = ""
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val pending = pendingImport
        if (uri != null && pending != null) {
            viewModel.import(uri.toString(), pending.first, pending.second)
        }
        pendingImport = null
        importPassphrase = ""
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionTitle(stringResource(R.string.settings_security))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_enable_lock),
                checked = state.lockEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) viewModel.openEnablePin() else viewModel.openDisablePin()
                },
            )
            if (state.lockEnabled) {
                SettingsClickRow(
                    title = stringResource(R.string.settings_change_pin),
                    onClick = viewModel::openChangePin,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_biometric),
                    checked = state.biometricEnabled,
                    onCheckedChange = viewModel::setBiometric,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.settings_appearance))
            Text(
                text = stringResource(R.string.settings_theme),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ThemeMode.entries.forEach { mode ->
                    val label = when (mode) {
                        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                    }
                    FilterChip(
                        selected = state.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(label) },
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.settings_data))
            SettingsClickRow(
                title = stringResource(R.string.settings_export),
                onClick = viewModel::openExport,
                enabled = !state.isBusy,
            )
            SettingsClickRow(
                title = stringResource(R.string.settings_import),
                onClick = viewModel::openImport,
                enabled = !state.isBusy,
            )
            SettingsClickRow(
                title = stringResource(R.string.settings_erase),
                onClick = viewModel::openErase,
                enabled = !state.isBusy,
                destructive = true,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.settings_about))
            Text(
                text = stringResource(R.string.settings_about_version, state.appVersion),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_about_schema, state.schemaVersion),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_about_local),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (state.showEnablePin) {
        PinEnableDialog(
            onDismiss = viewModel::dismissDialogs,
            onConfirm = { pin, confirm -> viewModel.enablePin(pin, confirm) },
        )
    }
    if (state.showDisablePin) {
        PinSingleDialog(
            title = stringResource(R.string.settings_pin_enter_current),
            onDismiss = viewModel::dismissDialogs,
            onConfirm = { pin -> viewModel.disablePin(pin) },
        )
    }
    if (state.showChangePin) {
        PinChangeDialog(
            onDismiss = viewModel::dismissDialogs,
            onConfirm = { current, next, confirm -> viewModel.changePin(current, next, confirm) },
        )
    }
    if (state.showEnableBiometric) {
        PinSingleDialog(
            title = stringResource(R.string.settings_biometric_confirm_title),
            onDismiss = viewModel::dismissDialogs,
            onConfirm = viewModel::confirmEnableBiometric,
        )
    }
    if (state.showExport) {
        PassphraseDialog(
            title = stringResource(R.string.settings_export),
            confirmLabel = stringResource(R.string.settings_export),
            onDismiss = {
                exportPassphrase = ""
                viewModel.dismissDialogs()
            },
            passphrase = exportPassphrase,
            onPassphraseChange = { exportPassphrase = it },
            onConfirm = {
                pendingExportPassphrase = exportPassphrase.ifBlank { null }
                val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))
                exportLauncher.launch("finance-tracker-backup-$stamp.json")
                viewModel.dismissDialogs()
            },
        )
    }
    if (state.showImport) {
        ImportDialog(
            mode = importMode,
            onModeChange = { importMode = it },
            passphrase = importPassphrase,
            onPassphraseChange = { importPassphrase = it },
            onDismiss = {
                importPassphrase = ""
                viewModel.dismissDialogs()
            },
            onConfirm = {
                pendingImport = importMode to importPassphrase.ifBlank { null }
                importLauncher.launch(arrayOf("application/json", "*/*"))
                viewModel.dismissDialogs()
            },
        )
    }
    if (state.showErase) {
        EraseDialog(
            confirmText = state.eraseConfirmText,
            onConfirmTextChange = viewModel::setEraseConfirmText,
            onDismiss = viewModel::dismissDialogs,
            requirePin = state.hasPin,
            onConfirm = viewModel::erase,
            busy = state.isBusy,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsClickRow(
    title: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            destructive -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

@Composable
private fun PinEnableDialog(
    onDismiss: () -> Unit,
    onConfirm: (CharArray, CharArray) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { char -> char in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.settings_pin_title)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter { char -> char in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.settings_pin_confirm_title)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pinChars = pin.toCharArray()
                    val confirmChars = confirm.toCharArray()
                    pin = ""
                    confirm = ""
                    onConfirm(pinChars, confirmChars)
                },
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PinSingleDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { char -> char in '0'..'9' }.take(6) },
                label = { Text(stringResource(R.string.settings_pin_enter_current)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pinChars = pin.toCharArray()
                    pin = ""
                    onConfirm(pinChars)
                },
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PinChangeDialog(
    onDismiss: () -> Unit,
    onConfirm: (CharArray, CharArray, CharArray) -> Unit,
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_change_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it.filter { char -> char in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.settings_pin_enter_current)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = next,
                    onValueChange = { next = it.filter { char -> char in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.settings_pin_title)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter { char -> char in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.settings_pin_confirm_title)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val currentChars = current.toCharArray()
                    val nextChars = next.toCharArray()
                    val confirmChars = confirm.toCharArray()
                    current = ""
                    next = ""
                    confirm = ""
                    onConfirm(currentChars, nextChars, confirmChars)
                },
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PassphraseDialog(
    title: String,
    confirmLabel: String,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = passphrase,
                onValueChange = onPassphraseChange,
                label = { Text(stringResource(R.string.settings_passphrase_optional)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ImportDialog(
    mode: ImportMode,
    onModeChange: (ImportMode) -> Unit,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ImportModeRow(
                    label = stringResource(R.string.settings_import_merge),
                    selected = mode == ImportMode.MERGE,
                    onClick = { onModeChange(ImportMode.MERGE) },
                )
                ImportModeRow(
                    label = stringResource(R.string.settings_import_replace),
                    selected = mode == ImportMode.REPLACE,
                    onClick = { onModeChange(ImportMode.REPLACE) },
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text(stringResource(R.string.settings_passphrase_optional)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.settings_import))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ImportModeRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EraseDialog(
    confirmText: String,
    onConfirmTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    requirePin: Boolean,
    onConfirm: (CharArray?) -> Unit,
    busy: Boolean,
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_erase_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        if (requirePin) {
                            R.string.settings_erase_body_with_pin
                        } else {
                            R.string.settings_erase_body
                        },
                    ),
                )
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = onConfirmTextChange,
                    label = { Text(stringResource(R.string.settings_erase_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (requirePin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            pin = it.filter { char -> char in '0'..'9' }.take(6)
                        },
                        label = { Text(stringResource(R.string.settings_erase_pin_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pinChars = pin.takeIf { requirePin }?.toCharArray()
                    pin = ""
                    onConfirm(pinChars)
                },
                enabled = confirmText == "DELETE" && (!requirePin || pin.length == 6) && !busy,
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
