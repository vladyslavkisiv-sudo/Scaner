package com.example.lanarpscanner

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ScannerColors {
    val Background = Color(0xFF0B1219)
    val Surface = Color(0xFF121C26)
    val SurfaceElevated = Color(0xFF182532)
    val SurfaceVariant = Color(0xFF1E2E3E)
    val Border = Color(0xFF26394D)
    val Accent = Color(0xFF4CE0C5)
    val AccentMuted = Color(0x264CE0C5)
    val Secondary = Color(0xFF56A8FF)
    val SecondaryMuted = Color(0x2656A8FF)
    val Warning = Color(0xFFFFB74D)
    val WarningMuted = Color(0x26FFB74D)
    val Danger = Color(0xFFFF6B6B)
    val DangerMuted = Color(0x26FF6B6B)
    val TextPrimary = Color(0xFFEBF3F7)
    val TextSecondary = Color(0xFF93A8B8)
    val TextMuted = Color(0xFF6B8194)
}

private val DarkScheme = darkColorScheme(
    primary = ScannerColors.Accent,
    onPrimary = Color(0xFF04201C),
    primaryContainer = ScannerColors.AccentMuted,
    onPrimaryContainer = ScannerColors.Accent,
    secondary = ScannerColors.Secondary,
    onSecondary = Color(0xFF051C36),
    secondaryContainer = ScannerColors.SecondaryMuted,
    onSecondaryContainer = ScannerColors.Secondary,
    error = ScannerColors.Danger,
    onError = Color(0xFF2C0606),
    background = ScannerColors.Background,
    onBackground = ScannerColors.TextPrimary,
    surface = ScannerColors.Surface,
    onSurface = ScannerColors.TextPrimary,
    surfaceVariant = ScannerColors.SurfaceVariant,
    onSurfaceVariant = ScannerColors.TextSecondary,
    outline = ScannerColors.Border
)

@Composable
fun ScannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content
    )
}
