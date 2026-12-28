package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderSubtle = StudioBorder.copy(alpha = 0.55f)

private val BuntyDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = InkOnCyan,
    primaryContainer = CyanMuted,
    onPrimaryContainer = ElectricCyan,
    secondary = NeonViolet,
    onSecondary = InkOnViolet,
    secondaryContainer = VioletMuted,
    onSecondaryContainer = NeonViolet,
    tertiary = HotMagenta,
    onTertiary = InkOnMagenta,
    tertiaryContainer = MagentaMuted,
    onTertiaryContainer = HotMagenta,
    background = VoidObsidian,
    onBackground = TextPrimary,
    surface = DeepSlate,
    onSurface = TextPrimary,
    surfaceVariant = StudioCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = StudioCard,
    surfaceContainerHigh = StudioCardElevated,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = ColorBorderSubtle,
    error = ErrorCrimson,
    onError = InkOnMagenta,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCrimson,
)

val BuntyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun BuntyAiVoiceTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BuntyDarkColorScheme,
        typography = AppTypography,
        shapes = BuntyShapes,
        content = content,
    )
}
