package com.skyfall.android.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SkyFallObsidian = Color(0xFF0B1020)
val SkyFallSurface = Color(0xFF121A2F)
val SkyFallSurfaceElevated = Color(0xFF19233D)
val SkyFallBorder = Color(0xFF263352)
val SkyFallCyan = Color(0xFF22D3EE)
val SkyFallBlue = Color(0xFF0EA5E9)
val SkyFallText = Color(0xFFF1F5F9)
val SkyFallMuted = Color(0xFF94A3B8)
val SkyFallSuccess = Color(0xFF22C55E)
val SkyFallWarning = Color(0xFFF59E0B)
val SkyFallError = Color(0xFFEF4444)

private val SkyFallDarkScheme = darkColorScheme(
    primary = SkyFallBlue,
    onPrimary = Color(0xFFFFFFFF),
    secondary = SkyFallCyan,
    onSecondary = SkyFallObsidian,
    background = SkyFallObsidian,
    onBackground = SkyFallText,
    surface = SkyFallSurface,
    onSurface = SkyFallText,
    surfaceVariant = SkyFallSurfaceElevated,
    onSurfaceVariant = SkyFallMuted,
    outline = SkyFallBorder,
    error = SkyFallError,
)

@Composable
fun SkyFallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SkyFallDarkScheme,
        content = content
    )
}
