package com.example.core.theme

import androidx.compose.ui.graphics.Color

/**
 * Convenience aliases referencing the default RAIHANEX Player palette tokens.
 * UI composables should prefer [RaihanexTheme.colors] or MaterialTheme.colorScheme.
 */
object RaihanexPalette {
    val Obsidian: Color = ThemePresets.ObsidianCrimson.tokens.background
    val Crimson: Color = ThemePresets.ObsidianCrimson.tokens.primary
    val SurfaceDark: Color = ThemePresets.ObsidianCrimson.tokens.surface
    val SurfaceElevated: Color = ThemePresets.ObsidianCrimson.tokens.surfaceElevated
    val OutlineDark: Color = ThemePresets.ObsidianCrimson.tokens.outline
}
