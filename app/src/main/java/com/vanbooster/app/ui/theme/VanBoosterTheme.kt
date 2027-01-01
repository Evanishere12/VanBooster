package com.vanbooster.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val VanBoosterColors = darkColorScheme(
    primary = Color(0xFF69D8F5),
    onPrimary = Color(0xFF06232D),
    secondary = Color(0xFFB6A0FF),
    background = Color(0xFF080D16),
    surface = Color(0xFF111A27),
    surfaceVariant = Color(0xFF1A2636),
    onBackground = Color(0xFFF3F7FC),
    onSurface = Color(0xFFF3F7FC),
    onSurfaceVariant = Color(0xFFA5B2C2),
    outline = Color(0xFF344457)
)

@Composable
fun VanBoosterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VanBoosterColors,
        content = content
    )
}
