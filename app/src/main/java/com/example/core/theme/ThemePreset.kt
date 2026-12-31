package com.example.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Centralized semantic color tokens for RAIHANEX Player.
 * Changing or adding a [ThemePreset] automatically re-themes the entire app.
 */
@Immutable
data class RaihanexColorTokens(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val outlineSubtle: Color,
    val primary: Color,
    val primaryMuted: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val scrim: Color,
    val isDark: Boolean = true,
)

@Immutable
data class ThemePreset(
    val id: String,
    val displayName: String,
    val tokens: RaihanexColorTokens,
)

object ThemePresets {
    /** Default RAIHANEX Player palette: Dark #0A0B0E + Crimson #E11D48 */
    val ObsidianCrimson = ThemePreset(
        id = "obsidian_crimson",
        displayName = "Obsidian Crimson",
        tokens = RaihanexColorTokens(
            background = Color(0xFF0A0B0E),
            surface = Color(0xFF111319),
            surfaceElevated = Color(0xFF181B24),
            surfaceHigh = Color(0xFF222633),
            outline = Color(0xFF2B3040),
            outlineSubtle = Color(0xFF1C202B),
            primary = Color(0xFFE11D48),
            primaryMuted = Color(0xFF3A121E),
            onPrimary = Color(0xFFFFFFFF),
            textPrimary = Color(0xFFF5F6F9),
            textSecondary = Color(0xFF9EA5B5),
            textTertiary = Color(0xFF6B7285),
            success = Color(0xFF22C55E),
            warning = Color(0xFFF59E0B),
            error = Color(0xFFEF4444),
            scrim = Color(0xB3000000),
            isDark = true,
        ),
    )

    val MidnightCyan = ThemePreset(
        id = "midnight_cyan",
        displayName = "Midnight Cyan",
        tokens = RaihanexColorTokens(
            background = Color(0xFF070B10),
            surface = Color(0xFF0F151E),
            surfaceElevated = Color(0xFF161F2C),
            surfaceHigh = Color(0xFF202C3D),
            outline = Color(0xFF2A394D),
            outlineSubtle = Color(0xFF192433),
            primary = Color(0xFF06B6D4),
            primaryMuted = Color(0xFF0D2E38),
            onPrimary = Color(0xFF03151A),
            textPrimary = Color(0xFFF2F7FA),
            textSecondary = Color(0xFF93A6B8),
            textTertiary = Color(0xFF64788C),
            success = Color(0xFF22C55E),
            warning = Color(0xFFF59E0B),
            error = Color(0xFFEF4444),
            scrim = Color(0xB3000000),
            isDark = true,
        ),
    )

    val AmberNoir = ThemePreset(
        id = "amber_noir",
        displayName = "Amber Noir",
        tokens = RaihanexColorTokens(
            background = Color(0xFF0B0A09),
            surface = Color(0xFF141210),
            surfaceElevated = Color(0xFF1D1A16),
            surfaceHigh = Color(0xFF29241E),
            outline = Color(0xFF3A332A),
            outlineSubtle = Color(0xFF231F1A),
            primary = Color(0xFFF59E0B),
            primaryMuted = Color(0xFF38270B),
            onPrimary = Color(0xFF1A1102),
            textPrimary = Color(0xFFF7F4F0),
            textSecondary = Color(0xFFB3A99B),
            textTertiary = Color(0xFF7A7164),
            success = Color(0xFF22C55E),
            warning = Color(0xFFF59E0B),
            error = Color(0xFFEF4444),
            scrim = Color(0xB3000000),
            isDark = true,
        ),
    )

    val all: List<ThemePreset> = listOf(ObsidianCrimson, MidnightCyan, AmberNoir)
}
