package com.ypk.financetracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.ypk.financetracker.domain.model.ThemeMode

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.SYSTEM }

private val DarkColorScheme = darkColorScheme(
    primary = AccentMint,
    onPrimary = BgDark,
    secondary = AccentMint,
    onSecondary = BgDark,
    tertiary = WarningAmber,
    background = BgDark,
    onBackground = OnBgDark,
    surface = ElevatedDark,
    onSurface = OnBgDark,
    surfaceVariant = ElevatedDark,
    onSurfaceVariant = OnBgDark.copy(alpha = 0.75f),
    outline = OutlineDark,
    error = ActionRose,
)

private val LightColorScheme = lightColorScheme(
    primary = AccentMint,
    onPrimary = OnBgLight,
    secondary = AccentMint,
    onSecondary = OnBgLight,
    tertiary = WarningAmber,
    background = BgLight,
    onBackground = OnBgLight,
    surface = ElevatedLight,
    onSurface = OnBgLight,
    surfaceVariant = ElevatedLight,
    onSurfaceVariant = OnBgLight.copy(alpha = 0.7f),
    outline = OutlineLight,
    error = ActionRose,
)

@Composable
fun FinanceTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) {
                dynamicDarkColorScheme(context).copy(
                    background = BgDark,
                    surface = ElevatedDark,
                )
            } else {
                dynamicLightColorScheme(context).copy(
                    background = BgLight,
                    surface = ElevatedLight,
                )
            }
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalThemeMode provides themeMode,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}

object FinanceTheme {
    val semantic: SemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSemanticColors.current
}
