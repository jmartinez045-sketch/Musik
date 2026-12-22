package com.kronometro.musik.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MusikDarkColors = darkColorScheme(
    primary = Color(0xFF9384FF),
    onPrimary = Color(0xFF140D3A),
    primaryContainer = Color(0xFF282058),
    onPrimaryContainer = Color(0xFFEAE5FF),
    secondary = Color(0xFF4BE0E5),
    onSecondary = Color(0xFF042628),
    secondaryContainer = Color(0xFF0F353A),
    onSecondaryContainer = Color(0xFFBDF7FA),
    tertiary = Color(0xFFFFB86C),
    onTertiary = Color(0xFF331D00),
    tertiaryContainer = Color(0xFF422A0E),
    onTertiaryContainer = Color(0xFFFFDFC0),
    background = Color(0xFF090B10),
    onBackground = Color(0xFFF2F4FC),
    surface = Color(0xFF11141E),
    onSurface = Color(0xFFF2F4FC),
    surfaceVariant = Color(0xFF191E2D),
    onSurfaceVariant = Color(0xFFA7B0C9),
    surfaceContainerHigh = Color(0xFF22283C),
    outline = Color(0xFF3B435E),
    outlineVariant = Color(0xFF262D42),
    error = Color(0xFFFF6B7A),
    onError = Color(0xFF38060E),
    errorContainer = Color(0xFF4A151D),
    onErrorContainer = Color(0xFFFFD9DD)
)

private val MusikTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

private val MusikShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun MusikTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusikDarkColors,
        typography = MusikTypography,
        shapes = MusikShapes,
        content = content
    )
}
