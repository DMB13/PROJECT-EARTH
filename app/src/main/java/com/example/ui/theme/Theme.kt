package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.AccessibilityConfig

private val AtlasDarkScheme = darkColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaDark,
    onPrimaryContainer = Color(0xFFFFE5D6),
    secondary = SavannaEmerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF174E35),
    onSecondaryContainer = Color(0xFFC8F7DF),
    tertiary = TopoCyan,
    onTertiary = Color(0xFF042638),
    background = AtlasBg,
    onBackground = TextPrimary,
    surface = AtlasSurface,
    onSurface = TextPrimary,
    surfaceVariant = AtlasSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = AtlasOutline,
    error = AlertCrimson
)

private val HighContrastDarkScheme = AtlasDarkScheme.copy(
    primary = Color(0xFFFF9E5E),
    secondary = Color(0xFF4ADE80),
    tertiary = Color(0xFF7DD3FC),
    background = Color(0xFF000000),
    surface = Color(0xFF0A0F14),
    surfaceVariant = Color(0xFF141E26),
    outline = Color(0xFF94A3B8)
)

private val ColorBlindSafeDarkScheme = AtlasDarkScheme.copy(
    primary = Color(0xFFE69F00), // Okabe-Ito orange
    secondary = Color(0xFF0072B2), // Okabe-Ito blue
    tertiary = Color(0xFF56B4E9), // Sky blue
    error = Color(0xFFD55E00)
)

private val AtlasLightScheme = lightColorScheme(
    primary = TerracottaDark,
    onPrimary = Color.White,
    secondary = Color(0xFF1D7A4E),
    onSecondary = Color.White,
    tertiary = Color(0xFF0284C7),
    background = ParchmentBg,
    onBackground = ParchmentText,
    surface = ParchmentSurface,
    onSurface = ParchmentText,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = Color(0xFF4B5C6B),
    outline = Color(0xFFBFC8D0),
    error = AlertCrimson
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun ProjectEarthTheme(
    accessibility: AccessibilityConfig = AccessibilityConfig(),
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val scheme = when {
        accessibility.highContrast -> HighContrastDarkScheme
        accessibility.colorBlindSafe -> ColorBlindSafeDarkScheme
        darkTheme -> AtlasDarkScheme
        else -> AtlasLightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = buildAppTypography(accessibility.textScale),
        shapes = AppShapes,
        content = content
    )
}
