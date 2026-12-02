package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MuseDarkColorScheme = darkColorScheme(
    primary = MuseIndigo,
    onPrimary = Color.White,
    primaryContainer = MuseIndigoContainer,
    onPrimaryContainer = MuseIndigoBright,
    secondary = MuseCyan,
    onSecondary = Color(0xFF042222),
    secondaryContainer = MuseCyanContainer,
    onSecondaryContainer = MuseCyan,
    tertiary = MuseAmber,
    onTertiary = Color(0xFF281800),
    tertiaryContainer = MuseAmberContainer,
    onTertiaryContainer = MuseAmber,
    background = ObsidianCanvas,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = MuseCoral,
    onError = Color.White,
    errorContainer = MuseCoralContainer,
    onErrorContainer = MuseCoral
)

private val MuseLightColorScheme = lightColorScheme(
    primary = LightIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E4FF),
    onPrimaryContainer = Color(0xFF231685),
    secondary = LightCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF7F3),
    onSecondaryContainer = Color(0xFF004F4A),
    tertiary = Color(0xFFB56B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFECCE),
    onTertiaryContainer = Color(0xFF472800),
    background = LightCanvas,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightInkSecondary,
    outline = LightOutline,
    error = Color(0xFFD93848),
    onError = Color.White
)

private val MuseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MuseTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MuseDarkColorScheme else MuseLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MuseTypography,
        shapes = MuseShapes,
        content = content
    )
}
