package com.nelangelscanner.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Ink = Color(0xFF0A1020)
    val Panel = Color(0xFF121B30)
    val PanelHigh = Color(0xFF1B2744)
    val Accent = Color(0xFF5B9BFF)
    val AccentSoft = Color(0xFF8DB7FF)
    val AccentDeep = Color(0xFF6F7CFF)
    val Muted = Color(0xFF8D9AB5)
    val Danger = Color(0xFFFF5A6E)
    val Success = Color(0xFF2ED47A)
}

@Composable
fun NelangelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            onPrimary = Palette.Ink,
            secondary = Palette.Accent,
            background = Palette.Ink,
            surface = Palette.Ink,
            onSurface = Color.White,
            surfaceVariant = Palette.Panel,
            onSurfaceVariant = Palette.Muted,
            error = Palette.Danger
        ),
        content = content
    )
}
