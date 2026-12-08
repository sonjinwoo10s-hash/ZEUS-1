package com.zeus.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OlympusDarkColorScheme = darkColorScheme(
    primary = OlympusColors.GoldPrimary,
    onPrimary = OlympusColors.Obsidian,
    primaryContainer = OlympusColors.GoldDeep,
    onPrimaryContainer = OlympusColors.GoldBright,
    secondary = OlympusColors.LightningCyan,
    onSecondary = OlympusColors.Obsidian,
    secondaryContainer = OlympusColors.LightningCyanDim,
    onSecondaryContainer = OlympusColors.LightningCyan,
    tertiary = OlympusColors.GoldBright,
    onTertiary = OlympusColors.Obsidian,
    background = OlympusColors.Obsidian,
    onBackground = OlympusColors.Marble,
    surface = OlympusColors.ObsidianSurface,
    onSurface = OlympusColors.Marble,
    surfaceVariant = OlympusColors.ObsidianElevated,
    onSurfaceVariant = OlympusColors.MarbleMuted,
    outline = OlympusColors.ObsidianBorder,
    outlineVariant = OlympusColors.GoldDeep,
    error = OlympusColors.Crimson,
    onError = OlympusColors.Marble,
    errorContainer = OlympusColors.CrimsonSoft,
    onErrorContainer = OlympusColors.Marble,
)

private val OlympusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Fixed Olympus brand theme. Material 3 dynamic color is intentionally disabled
 * to preserve Obsidian, Marble, Gold, and Lightning Cyan identity.
 */
@Composable
fun ZeusOlympusTheme(
    content: @Composable () -> Unit,
) {
    val typography = rememberOlympusTypography()
    MaterialTheme(
        colorScheme = OlympusDarkColorScheme,
        typography = typography,
        shapes = OlympusShapes,
        content = content,
    )
}
