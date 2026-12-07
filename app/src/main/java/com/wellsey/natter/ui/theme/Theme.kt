package com.wellsey.natter.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF06281C),
    secondary = Color(0xFF7DD3FC),
    background = Color(0xFF070B16),
    onBackground = Color.White,
    surface = Color(0xFF121A2E),
    onSurface = Color.White,
    surfaceContainer = Color(0xFF151D33),
    surfaceContainerHigh = Color(0xFF1A2340),
    onSurfaceVariant = Color(0xB3FFFFFF),
)

/** Natter is always dark, with frosted-glass panels over slowly drifting colour. */
@Composable
fun NatterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
