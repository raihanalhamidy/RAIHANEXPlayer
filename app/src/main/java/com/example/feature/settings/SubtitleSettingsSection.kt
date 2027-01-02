package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.core.data.SubtitleBackgroundColor
import com.example.core.data.SubtitleStyleSettings
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme

/**
 * Minimal subtitle background customization section with label-value summary and zero clutter.
 */
@Composable
fun SubtitleStyleSection(
    subtitleStyle: SubtitleStyleSettings,
    onSelectColor: (SubtitleBackgroundColor) -> Unit,
    onOpacityChange: (Int) -> Unit,
    onAssOverrideChange: (Boolean) -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    val previewBgColor = if (subtitleStyle.hasVisibleBackground) {
        Color(subtitleStyle.backgroundColor.previewRgbColor)
            .copy(alpha = subtitleStyle.backgroundOpacityPercent / 100f)
    } else {
        RaihanexOverlayColors.transparent
    }

    val activeSummary = when {
        !subtitleStyle.hasVisibleBackground -> SubtitleBackgroundColor.TRANSPARENT.displayName
        subtitleStyle.backgroundOpacityPercent < 100 -> "${subtitleStyle.backgroundOpacityPercent}%"
        else -> subtitleStyle.backgroundColor.displayName
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingLabelValueRow(
            label = stringResource(R.string.settings_sub_bg_title),
            value = activeSummary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            // Live subtitle preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sizes.subPreviewHeight)
                    .clip(RoundedCornerShape(radii.lg))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(radii.xs))
                        .background(previewBgColor)
                        .padding(
                            horizontal = spacing.sm,
                            vertical = spacing.xs,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.settings_sub_bg_preview_text),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = RaihanexOverlayColors.white,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Color presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                SubtitleBackgroundColor.entries.forEach { preset ->
                    val selected = preset == subtitleStyle.backgroundColor
                    Surface(
                        shape = RoundedCornerShape(radii.md),
                        color = if (selected) colors.primaryMuted else colors.surfaceElevated,
                        border = BorderStroke(
                            sizes.hairline,
                            if (selected) colors.primary else colors.outlineSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(sizes.subColorTileHeight)
                            .clip(RoundedCornerShape(radii.md))
                            .clickable { onSelectColor(preset) }
                            .testTag("settings_sub_color_${preset.storageKey}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = spacing.xs),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(sizes.subColorDotSize)
                                    .clip(CircleShape)
                                    .background(
                                        if (preset == SubtitleBackgroundColor.TRANSPARENT) {
                                            RaihanexOverlayColors.transparent
                                        } else {
                                            Color(preset.previewRgbColor)
                                        },
                                    )
                                    .border(
                                        width = sizes.hairline,
                                        color = if (selected) colors.primary else colors.textTertiary,
                                        shape = CircleShape,
                                    ),
                            )
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = spacing.xs),
                            )
                        }
                    }
                }
            }

            // Opacity slider (0% - 100%)
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_sub_bg_opacity_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "${subtitleStyle.backgroundOpacityPercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.primary,
                    )
                }
                Slider(
                    value = subtitleStyle.backgroundOpacityPercent.toFloat(),
                    onValueChange = { onOpacityChange(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary,
                        inactiveTrackColor = colors.surfaceHigh,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sub_opacity_slider"),
                )
            }
        }

        // ASS/SSA override toggle row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAssOverrideChange(!subtitleStyle.overrideAss) }
                .testTag("settings_sub_ass_override_row")
                .padding(
                    horizontal = spacing.screenHorizontal,
                    vertical = spacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = stringResource(R.string.settings_sub_bg_ass_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = subtitleStyle.overrideAss,
                onCheckedChange = onAssOverrideChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceHigh,
                ),
                modifier = Modifier.testTag("settings_sub_ass_override_switch"),
            )
        }
    }
}
