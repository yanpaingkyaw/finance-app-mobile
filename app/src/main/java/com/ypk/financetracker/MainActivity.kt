package com.ypk.financetracker

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ypk.financetracker.domain.model.ThemeMode
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.ui.lock.LockScreen
import com.ypk.financetracker.ui.navigation.AppNavHost
import com.ypk.financetracker.ui.theme.FinanceTrackerTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by settingsRepository.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            val lockEnabled by settingsRepository.lockEnabled.collectAsStateWithLifecycle(
                initialValue = false,
            )
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(lockEnabled) {
                if (lockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { }
            }

            FinanceTrackerTheme(
                darkTheme = darkTheme,
                dynamicColor = true,
                themeMode = themeMode,
            ) {
                LockGatedContent(lockEnabled = lockEnabled)
            }
        }
    }
}

@Composable
private fun LockGatedContent(lockEnabled: Boolean) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var locked by remember(lockEnabled) { mutableStateOf(lockEnabled) }
    var backgroundedAt by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner, lockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    backgroundedAt = System.currentTimeMillis()
                }
                Lifecycle.Event.ON_START -> {
                    if (lockEnabled) {
                        val elapsed = System.currentTimeMillis() - backgroundedAt
                        if (backgroundedAt == 0L || elapsed > LOCK_TIMEOUT_MS) {
                            locked = true
                        }
                    } else {
                        locked = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (lockEnabled && locked) {
        LockScreen(onUnlocked = { locked = false })
    } else {
        AppNavHost()
    }
}

private const val LOCK_TIMEOUT_MS = 60_000L
