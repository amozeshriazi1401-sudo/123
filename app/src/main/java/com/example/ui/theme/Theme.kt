package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KadroDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = OnCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanSoft,
    secondary = AmberSecondary,
    onSecondary = OnAmber,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberGlow,
    tertiary = EmeraldSuccess,
    tertiaryContainer = EmeraldContainer,
    background = ObsidianBg,
    onBackground = OnSurfaceText,
    surface = SurfaceDark,
    onSurface = OnSurfaceText,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceVariantDark,
    surfaceContainerHigh = SurfaceBrightDark,
    surfaceContainerHighest = Color(0xFF2D364C),
    outline = OutlineDark,
    outlineVariant = CardStrokeSubtle,
    error = CrimsonError,
    errorContainer = CrimsonContainer
)

private val KadroShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KadroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KadroDarkColorScheme,
        typography = KadroTypography,
        shapes = KadroShapes,
        content = content
    )
}
