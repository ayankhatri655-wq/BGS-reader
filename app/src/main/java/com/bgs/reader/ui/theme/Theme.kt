package com.bgs.reader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import com.bgs.reader.data.model.AppThemeMode
import com.bgs.reader.data.model.ColorThemePreset
import com.bgs.reader.data.model.ReaderColorFilter
import com.bgs.reader.data.preferences.UserSettings

@Composable
fun BgsReaderTheme(
    settings: UserSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
    }
    val isAmoled = settings.themeMode == AppThemeMode.AMOLED

    val primary = if (settings.colorPreset == ColorThemePreset.CUSTOM) {
        Color(settings.customAccentArgb)
    } else {
        settings.colorPreset.primary
    }
    val secondary = if (settings.colorPreset == ColorThemePreset.CUSTOM) {
        Color(settings.customAccentArgb).copy(alpha = 0.85f)
    } else {
        settings.colorPreset.secondary
    }

    val colorScheme: ColorScheme = if (useDark) {
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.colorPreset == ColorThemePreset.OCEAN_BLUE) {
            dynamicDarkColorScheme(LocalContext.current)
        } else {
            darkColorScheme(
                primary = primary,
                secondary = secondary,
                tertiary = Color(0xFFF59E0B)
            )
        }
        if (isAmoled) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF111111),
                surfaceContainer = Color(0xFF0A0A0A)
            )
        } else if (settings.highContrastUi) {
            base.copy(
                background = Color.Black,
                surface = Color(0xFF0F172A),
                onBackground = Color.White,
                onSurface = Color.White
            )
        } else {
            base
        }
    } else {
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.colorPreset == ColorThemePreset.OCEAN_BLUE) {
            dynamicLightColorScheme(LocalContext.current)
        } else {
            lightColorScheme(
                primary = primary,
                secondary = secondary,
                tertiary = Color(0xFFD97706)
            )
        }
        if (settings.highContrastUi) {
            base.copy(
                background = Color.White,
                surface = Color.White,
                onBackground = Color.Black,
                onSurface = Color.Black
            )
        } else {
            base
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

/**
 * Zero-RAM GPU ColorFilter for reading modes (Classic Invert, Smart Dark Invert, Sepia, High Contrast).
 */
fun readerPageColorFilter(filter: ReaderColorFilter): ColorFilter? = when (filter) {
    ReaderColorFilter.NORMAL -> null
    ReaderColorFilter.CLASSIC_INVERT -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    ReaderColorFilter.SMART_DARK_INVERT -> ColorFilter.colorMatrix(
        // Softened dark invert with warm-slate floor (#14161A) so glare is reduced
        ColorMatrix(
            floatArrayOf(
                -0.88f, 0f, 0f, 0f, 232f,
                0f, -0.88f, 0f, 0f, 234f,
                0f, 0f, -0.85f, 0f, 238f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    ReaderColorFilter.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.95f, 0f, 0f, 0f, 0f,
                0f, 0.88f, 0f, 0f, 0f,
                0f, 0f, 0.72f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    ReaderColorFilter.HIGH_CONTRAST -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.4f, 0f, 0f, 0f, -45f,
                0f, 1.4f, 0f, 0f, -45f,
                0f, 0f, 1.4f, 0f, -45f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}
