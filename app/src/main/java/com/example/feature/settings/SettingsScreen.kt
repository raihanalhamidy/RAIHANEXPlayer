package com.example.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.R
import com.example.core.data.AppSettings
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleBackgroundColor
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.ThemePreset
import com.example.core.theme.ThemePresets
import com.example.core.theme.raihanexTextFieldColors
import com.example.core.ui.AppSectionHeader
import com.example.core.ui.AppTopBar

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSelectThemePreset: (ThemePreset) -> Unit,
    onSelectSeekStep: (Int) -> Unit,
    onSelectDecoderMode: (DecoderMode) -> Unit,
    onSelectSubtitleBackgroundColor: (SubtitleBackgroundColor) -> Unit,
    onSetSubtitleBackgroundOpacity: (Int) -> Unit,
    onSetSubtitleAssOverride: (Boolean) -> Unit,
    onOpenMenu: () -> Unit,
    onReturnToLocal: () -> Unit,
) {
    BackHandler(onBack = onReturnToLocal)
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    Scaffold(
        containerColor = colors.background,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.placeholder_settings_title),
                onOpenMenu = onOpenMenu,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = sizes.settingsMaxWidth)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(vertical = spacing.sm),
            ) {
                item(key = "category_player") {
                    AppSectionHeader(title = stringResource(R.string.settings_category_player))
                }

                item(key = "seek_step_section") {
                    SeekStepSection(
                        currentSeconds = settings.seekStepSeconds,
                        onSelectSeconds = onSelectSeekStep,
                    )
                    SectionDivider()
                }

                item(key = "decoder_section") {
                    DecoderModeSection(
                        currentMode = settings.decoderMode,
                        onSelectMode = onSelectDecoderMode,
                    )
                    SectionDivider()
                }

                item(key = "category_subtitle") {
                    AppSectionHeader(title = stringResource(R.string.settings_category_subtitle))
                }

                item(key = "subtitle_style_section") {
                    SubtitleStyleSection(
                        subtitleStyle = settings.subtitleStyle,
                        onSelectColor = onSelectSubtitleBackgroundColor,
                        onOpacityChange = onSetSubtitleBackgroundOpacity,
                        onAssOverrideChange = onSetSubtitleAssOverride,
                    )
                    SectionDivider()
                }

                item(key = "category_other") {
                    AppSectionHeader(title = stringResource(R.string.settings_category_other))
                }

                item(key = "theme_section") {
                    ThemePresetSection(
                        activePreset = settings.themePreset,
                        onSelectPreset = onSelectThemePreset,
                    )
                }

                item(key = "settings_bottom_spacer") {
                    Spacer(modifier = Modifier.height(spacing.xl))
                }
            }
        }
    }
}

@Composable
internal fun SettingLabelValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = spacing.screenHorizontal,
                vertical = spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary,
        )
    }
}

@Composable
private fun SectionDivider() {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    HorizontalDivider(
        thickness = sizes.hairline,
        color = colors.outlineSubtle,
        modifier = Modifier.padding(vertical = spacing.md),
    )
}

@Composable
private fun ThemePresetSection(
    activePreset: ThemePreset,
    onSelectPreset: (ThemePreset) -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingLabelValueRow(
            label = stringResource(R.string.settings_theme_title),
            value = activePreset.displayName,
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        ThemePresets.all.forEach { preset ->
            val selected = preset.id == activePreset.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.settingOptionMinHeight)
                    .background(if (selected) colors.primaryMuted else RaihanexOverlayColors.transparent)
                    .clickable { onSelectPreset(preset) }
                    .testTag("settings_theme_${preset.id}")
                    .padding(
                        horizontal = spacing.screenHorizontal,
                        vertical = spacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(sizes.colorSwatchSize)
                        .clip(CircleShape)
                        .background(preset.tokens.background)
                        .padding(sizes.colorSwatchInnerPadding)
                        .clip(CircleShape)
                        .background(preset.tokens.primary),
                )
                Text(
                    text = preset.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.settings_theme_active),
                        tint = colors.primary,
                        modifier = Modifier.size(sizes.iconSm),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeekStepSection(
    currentSeconds: Int,
    onSelectSeconds: (Int) -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii
    val focusManager = LocalFocusManager.current

    var customInput by rememberSaveable { mutableStateOf(currentSeconds.toString()) }
    var showError by remember { mutableStateOf(false) }
    var isInputFocused by remember { mutableStateOf(false) }

    // Keep text field synced with DataStore updates without clobbering active typing
    LaunchedEffect(currentSeconds) {
        if (!isInputFocused) {
            customInput = currentSeconds.toString()
            showError = false
        }
    }

    val applyCustomValue = {
        val parsed = customInput.trim().toIntOrNull()
        if (parsed != null && parsed in AppSettings.MIN_SEEK_STEP_SECONDS..AppSettings.MAX_SEEK_STEP_SECONDS) {
            showError = false
            customInput = parsed.toString()
            onSelectSeconds(parsed)
            focusManager.clearFocus()
        } else {
            showError = true
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingLabelValueRow(
            label = stringResource(R.string.settings_seek_title),
            value = stringResource(R.string.settings_seek_value_format, currentSeconds),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                AppSettings.SEEK_STEP_PRESETS.forEach { presetSeconds ->
                    val selected = currentSeconds == presetSeconds
                    Surface(
                        shape = RoundedCornerShape(radii.md),
                        color = if (selected) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(sizes.buttonHeight)
                            .clip(RoundedCornerShape(radii.md))
                            .clickable {
                                focusManager.clearFocus()
                                customInput = presetSeconds.toString()
                                showError = false
                                onSelectSeconds(presetSeconds)
                            }
                            .testTag("settings_seek_preset_$presetSeconds"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(
                                    R.string.settings_seek_value_format,
                                    presetSeconds,
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                ),
                                color = if (selected) colors.onPrimary else colors.textPrimary,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { raw ->
                        val digitsOnly = raw.filter { it.isDigit() }.take(3)
                        customInput = digitsOnly
                        showError = false
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.settings_seek_custom_label),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        {
                            Text(
                                text = stringResource(R.string.settings_seek_invalid),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { applyCustomValue() }),
                    colors = raihanexTextFieldColors(
                        containerColor = RaihanexOverlayColors.transparent,
                    ),
                    shape = RoundedCornerShape(radii.lg),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            isInputFocused = focusState.isFocused
                            if (!focusState.isFocused && !showError) {
                                customInput = currentSeconds.toString()
                            }
                        }
                        .testTag("settings_seek_custom_input"),
                )

                Button(
                    onClick = applyCustomValue,
                    shape = RoundedCornerShape(radii.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    modifier = Modifier
                        .padding(top = spacing.sm)
                        .height(sizes.buttonHeight)
                        .testTag("settings_seek_apply_button"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_seek_apply),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun DecoderModeSection(
    currentMode: DecoderMode,
    onSelectMode: (DecoderMode) -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingLabelValueRow(
            label = stringResource(R.string.settings_decoder_title),
            value = currentMode.shortBadge,
        )
        DecoderMode.entries.forEach { mode ->
            val selected = mode == currentMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.settingOptionMinHeight)
                    .clickable { onSelectMode(mode) }
                    .testTag("settings_decoder_${mode.name.lowercase()}")
                    .padding(
                        horizontal = spacing.screenHorizontal,
                        vertical = spacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { onSelectMode(mode) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = colors.primary,
                        unselectedColor = colors.textSecondary,
                    ),
                )
                Text(
                    text = mode.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
        }
    }
}
