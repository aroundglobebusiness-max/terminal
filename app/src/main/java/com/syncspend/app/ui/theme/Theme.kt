package com.syncspend.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AppBackground = Color(0xFFF2F2F7)
val AppCard = Color(0xFFFFFFFF)
val AppText = Color(0xFF000000)
val AppSecondary = Color(0xFF8E8E93)
val AppBlue = Color(0xFF007AFF)
val AppGreen = Color(0xFF34C759)
val AppOrange = Color(0xFFFF9500)
val AppRed = Color(0xFFFF3B30)
val AppDivider = Color(0xFFC6C6C8)

private val LightColors = lightColorScheme(
    primary = AppBlue,
    secondary = AppSecondary,
    background = AppBackground,
    surface = AppCard,
    onBackground = AppText,
    onSurface = AppText,
    error = AppRed
)

private val DarkColors = darkColorScheme(
    primary = AppBlue,
    secondary = AppSecondary,
    background = AppBackground,
    surface = AppCard,
    onBackground = AppText,
    onSurface = AppText,
    error = AppRed
)

@Composable
fun SyncSpendTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = SyncSpendTypography,
        content = content
    )
}
