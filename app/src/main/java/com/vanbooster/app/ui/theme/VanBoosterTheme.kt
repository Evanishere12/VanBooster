package com.vanbooster.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val VanBoosterColors = darkColorScheme(
    primary = Color(0xFF79E3FF),
    onPrimary = Color(0xFF05212B),
    primaryContainer = Color(0xFF12394C),
    onPrimaryContainer = Color(0xFFD4F6FF),
    secondary = Color(0xFFB9A7FF),
    onSecondary = Color(0xFF21163D),
    secondaryContainer = Color(0xFF342957),
    onSecondaryContainer = Color(0xFFE9E0FF),
    tertiary = Color(0xFF7CE8D0),
    background = Color(0xFF070C15),
    surface = Color(0xFF101B2B),
    surfaceVariant = Color(0xFF192A40),
    onBackground = Color(0xFFF4F8FF),
    onSurface = Color(0xFFF4F8FF),
    onSurfaceVariant = Color(0xFFA9B9CB),
    outline = Color(0xFF49627B),
    outlineVariant = Color(0xFF263C53)
)

@Composable
fun VanBoosterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VanBoosterColors,
        content = content
    )
}
