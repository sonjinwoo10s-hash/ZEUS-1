package com.zeus.core.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object OlympusColors {
    val Obsidian = Color(0xFF0A0E1A)
    val ObsidianSurface = Color(0xFF111626)
    val ObsidianElevated = Color(0xFF182035)
    val ObsidianBorder = Color(0xFF2B3654)

    val Marble = Color(0xFFF4F1EA)
    val MarbleMuted = Color(0xFFB3ADA0)

    val GoldPrimary = Color(0xFFD4AF37)
    val GoldBright = Color(0xFFF5D77A)
    val GoldDeep = Color(0xFF8C6D1F)

    val LightningCyan = Color(0xFF6FE3FF)
    val LightningCyanDim = Color(0xFF1A4B5C)

    val Crimson = Color(0xFFB3122E)
    val CrimsonSoft = Color(0xFF3E101C)

    val EmeraldCached = Color(0xFF4CD995)

    val GoldGradient: Brush = Brush.linearGradient(
        colors = listOf(GoldPrimary, GoldBright),
    )

    val GoldVerticalGradient: Brush = Brush.verticalGradient(
        colors = listOf(GoldBright, GoldPrimary, GoldDeep),
    )
}
