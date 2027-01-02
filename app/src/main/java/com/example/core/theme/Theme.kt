package com.example.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LocalRaihanexTokens = staticCompositionLocalOf {
    ThemePresets.ObsidianCrimson.tokens
}

private val LocalThemePreset = staticCompositionLocalOf {
    ThemePresets.ObsidianCrimson
}

val RaihanexShapes = Shapes(
    small = RoundedCornerShape(RaihanexRadii.md),
    medium = RoundedCornerShape(RaihanexRadii.lg),
    large = RoundedCornerShape(RaihanexRadii.xxl),
    extraLarge = RoundedCornerShape(RaihanexRadii.extraLarge),
)

private fun RaihanexColorTokens.toMaterialColorScheme(): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryMuted,
    onPrimaryContainer = textPrimary,
    secondary = textSecondary,
    onSecondary = background,
    secondaryContainer = surfaceHigh,
    onSecondaryContainer = textPrimary,
    tertiary = primary,
    onTertiary = onPrimary,
    background = background,
    onBackground = textPrimary,
    surface = surface,
    onSurface = textPrimary,
    surfaceVariant = surfaceElevated,
    onSurfaceVariant = textSecondary,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceElevated,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHigh,
    outline = outline,
    outlineVariant = outlineSubtle,
    error = error,
    onError = onPrimary,
    scrim = scrim,
)

@Composable
fun RaihanexTheme(
    preset: ThemePreset = ThemePresets.ObsidianCrimson,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalRaihanexTokens provides preset.tokens,
        LocalThemePreset provides preset,
    ) {
        MaterialTheme(
            colorScheme = preset.tokens.toMaterialColorScheme(),
            typography = RaihanexTypography,
            shapes = RaihanexShapes,
            content = content,
        )
    }
}

object RaihanexTheme {
    val colors: RaihanexColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalRaihanexTokens.current

    val preset: ThemePreset
        @Composable
        @ReadOnlyComposable
        get() = LocalThemePreset.current

    val spacing: RaihanexSpacing = RaihanexSpacing
    val sizes: RaihanexSizes = RaihanexSizes
    val radii: RaihanexRadii = RaihanexRadii
}

/**
 * Shared OutlinedTextField color palette derived strictly from [RaihanexTheme.colors].
 */
@Composable
fun raihanexTextFieldColors(
    unfocusedBorderColor: Color = RaihanexTheme.colors.outline,
    containerColor: Color = RaihanexTheme.colors.surface,
) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RaihanexTheme.colors.primary,
    unfocusedBorderColor = unfocusedBorderColor,
    errorBorderColor = RaihanexTheme.colors.error,
    focusedTextColor = RaihanexTheme.colors.textPrimary,
    unfocusedTextColor = RaihanexTheme.colors.textPrimary,
    focusedLabelColor = RaihanexTheme.colors.primary,
    unfocusedLabelColor = RaihanexTheme.colors.textSecondary,
    focusedPlaceholderColor = RaihanexTheme.colors.textTertiary,
    unfocusedPlaceholderColor = RaihanexTheme.colors.textTertiary,
    cursorColor = RaihanexTheme.colors.primary,
    focusedContainerColor = containerColor,
    unfocusedContainerColor = containerColor,
)
