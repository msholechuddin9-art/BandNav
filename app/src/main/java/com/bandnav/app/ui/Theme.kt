package com.bandnav.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BandColors {
    val Background = Color(0xFF0B1220)
    val Surface = Color(0xFF131D31)
    val SurfaceElevated = Color(0xFF1B2842)
    val Cyan = Color(0xFF22D3EE)
    val Blue = Color(0xFF38BDF8)
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Rose = Color(0xFFFB7185)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Border = Color(0xFF243452)
}

private val BandDarkColorScheme = darkColorScheme(
    primary = BandColors.Cyan,
    onPrimary = Color(0xFF04111D),
    secondary = BandColors.Blue,
    onSecondary = Color(0xFF04111D),
    tertiary = BandColors.Emerald,
    background = BandColors.Background,
    onBackground = BandColors.TextPrimary,
    surface = BandColors.Surface,
    onSurface = BandColors.TextPrimary,
    surfaceVariant = BandColors.SurfaceElevated,
    onSurfaceVariant = BandColors.TextSecondary,
    error = BandColors.Rose
)

@Composable
fun BandNavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BandDarkColorScheme,
        content = content
    )
}
