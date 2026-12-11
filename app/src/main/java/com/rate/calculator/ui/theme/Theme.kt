package com.rate.calculator.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.rate.calculator.data.Accent
import com.rate.calculator.data.AppSettings

val HolidayRed = Color(0xFFE53935)

/** The four colours that change between accents; everything else stays the same. */
private class Palette(
    val primary: Long, val primaryContainer: Long, val onPrimaryContainer: Long,
    val darkPrimary: Long, val darkOnPrimary: Long, val darkPrimaryContainer: Long, val darkOnPrimaryContainer: Long,
)

private fun palette(accent: Accent): Palette = when (accent) {
    Accent.GREEN -> Palette(0xFF1B7F3B, 0xFFC8F0D2, 0xFF00210B, 0xFF8FD99F, 0xFF00391A, 0xFF00522A, 0xFFC8F0D2)
    Accent.PURPLE -> Palette(0xFF6B3FD4, 0xFFE8DDFF, 0xFF22005D, 0xFFCFBCFF, 0xFF381E72, 0xFF4F378A, 0xFFE8DDFF)
    Accent.ORANGE -> Palette(0xFFC25400, 0xFFFFDCC6, 0xFF3A1300, 0xFFFFB68A, 0xFF552200, 0xFF7A3400, 0xFFFFDCC6)
    Accent.TEAL -> Palette(0xFF00796B, 0xFFBDF0E8, 0xFF00201C, 0xFF7AD9CC, 0xFF003731, 0xFF00504A, 0xFFBDF0E8)
    // BLUE, and DYNAMIC on phones older than Android 12
    else -> Palette(0xFF1E5EE8, 0xFFDCE4FF, 0xFF001849, 0xFFB3C5FF, 0xFF002A75, 0xFF0D44B8, 0xFFDCE4FF)
}

/** Colour shown on the accent picker. */
fun accentSwatch(accent: Accent): Color = Color(palette(accent).primary)

/** The wallpaper option needs Android 12 (API 31). */
val dynamicColorAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private fun colorScheme(accent: Accent, dark: Boolean): ColorScheme {
    val p = palette(accent)
    return if (dark) darkColorScheme(
        primary = Color(p.darkPrimary),
        onPrimary = Color(p.darkOnPrimary),
        primaryContainer = Color(p.darkPrimaryContainer),
        onPrimaryContainer = Color(p.darkOnPrimaryContainer),
    ) else lightColorScheme(
        primary = Color(p.primary),
        onPrimary = Color.White,
        primaryContainer = Color(p.primaryContainer),
        onPrimaryContainer = Color(p.onPrimaryContainer),
        background = Color(0xFFF8F8FC),
        surface = Color(0xFFF8F8FC),
    )
}

@Composable
fun RateTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
    val dark = settings.themeMode.isDark(isSystemInDarkTheme())
    val context = LocalContext.current
    val scheme = if (settings.accent == Accent.DYNAMIC && dynamicColorAvailable) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        colorScheme(settings.accent, dark)
    }

    // Scales text (sp) only; spacing in dp stays the same. Stacks on top of the system font size.
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * settings.fontSize.scale),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
