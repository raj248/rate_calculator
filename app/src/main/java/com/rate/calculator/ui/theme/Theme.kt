package com.rate.calculator.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val HolidayRed = Color(0xFFE53935)

private val Light = lightColorScheme(
    primary = Color(0xFF1E5EE8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF001849),
    background = Color(0xFFF8F8FC),
    surface = Color(0xFFF8F8FC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB3C5FF),
    onPrimary = Color(0xFF002A75),
    primaryContainer = Color(0xFF0D44B8),
    onPrimaryContainer = Color(0xFFDCE4FF),
)

@Composable
fun RateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
