package com.kronometro.musik.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MusikDarkColors = darkColorScheme(
    primary = Color(0xFF8B7BFF),
    onPrimary = Color(0xFF120D31),
    primaryContainer = Color(0xFF2B235A),
    onPrimaryContainer = Color(0xFFE7E2FF),
    secondary = Color(0xFF5CE1E6),
    onSecondary = Color(0xFF062628),
    background = Color(0xFF0D0F17),
    onBackground = Color(0xFFF1F3FA),
    surface = Color(0xFF151824),
    onSurface = Color(0xFFF1F3FA),
    surfaceVariant = Color(0xFF202536),
    onSurfaceVariant = Color(0xFFB4BACD),
    error = Color(0xFFFF6B7A),
    onError = Color(0xFF33080E)
)

@Composable
fun MusikTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusikDarkColors,
        content = content
    )
}
