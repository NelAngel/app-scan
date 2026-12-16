package com.nelangelscanner.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Ink = Color(0xFF17191D)
    val Panel = Color(0xFF242830)
    val PanelHigh = Color(0xFF2E333D)
    val Orange = Color(0xFFFF9500)
    val Muted = Color(0xFF9AA1AC)
    val Danger = Color(0xFFFF5A5F)
    val Success = Color(0xFF34C759)
}

@Composable
fun NelangelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Orange,
            onPrimary = Palette.Ink,
            secondary = Palette.Orange,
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
