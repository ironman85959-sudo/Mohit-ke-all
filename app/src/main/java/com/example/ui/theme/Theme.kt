package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = FiltromLightPrimary,
    onPrimary = Color.White,
    primaryContainer = FiltromLightPrimaryContainer,
    onPrimaryContainer = FiltromLightInk,
    secondary = FiltromAmber,
    onSecondary = FiltromLightInk,
    secondaryContainer = FiltromAmberContainer,
    onSecondaryContainer = FiltromLightInk,
    tertiary = FiltromRed,
    onTertiary = Color.White,
    tertiaryContainer = FiltromRedContainer,
    onTertiaryContainer = FiltromRed,
    background = FiltromLightBg,
    onBackground = FiltromLightInk,
    surface = FiltromLightSurface,
    onSurface = FiltromLightInk,
    surfaceVariant = FiltromLightSurfaceAlt,
    onSurfaceVariant = FiltromLightMuted,
    outline = FiltromLightBorder,
    outlineVariant = FiltromLightBorder,
    error = FiltromRed,
    onError = Color.White,
    errorContainer = FiltromRedContainer,
    onErrorContainer = FiltromRed
)

private val DarkColorScheme = darkColorScheme(
    primary = FiltromDarkPrimary,
    onPrimary = FiltromDarkBg,
    primaryContainer = FiltromDarkPrimaryContainer,
    onPrimaryContainer = FiltromDarkInk,
    secondary = FiltromAmber,
    onSecondary = FiltromDarkBg,
    secondaryContainer = Color(0xFF3E2D12),
    onSecondaryContainer = FiltromAmber,
    tertiary = FiltromRed,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF4A182D),
    onTertiaryContainer = Color(0xFFFFB3CC),
    background = FiltromDarkBg,
    onBackground = FiltromDarkInk,
    surface = FiltromDarkSurface,
    onSurface = FiltromDarkInk,
    surfaceVariant = FiltromDarkSurfaceAlt,
    onSurfaceVariant = FiltromDarkMuted,
    outline = FiltromDarkBorder,
    outlineVariant = FiltromDarkBorder,
    error = Color(0xFFFF6B9D),
    onError = FiltromDarkBg,
    errorContainer = Color(0xFF4A182D),
    onErrorContainer = Color(0xFFFFB3CC)
)

val FiltromShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FiltromTheme(
    darkThemeMode: String = "system",
    content: @Composable () -> Unit
) {
    val isDark = when (darkThemeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = FiltromTypography,
        shapes = FiltromShapes,
        content = content
    )
}
