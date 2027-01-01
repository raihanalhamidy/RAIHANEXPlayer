package com.example.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.AppSettings
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleBackgroundColor
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.ThemePreset
import com.example.core.theme.ThemePresets
import com.example.feature.local.RaihanexTopBar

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

    Scaffold(
        containerColor = colors.background,
        topBar = {
            RaihanexTopBar(
                title = stringResource(R.string.placeholder_settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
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
                    .widthIn(max = 680.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Theme Preset section
                item(key = "theme_section") {
                    ThemePresetSection(
                        activePresetId = settings.themePresetId,
                        onSelectPreset = onSelectThemePreset,
                    )
                }

                // 2. Seek Step Duration section
                item(key = "seek_step_section") {
                    SeekStepSection(
                        currentSeconds = settings.seekStepSeconds,
                        onSelectSeconds = onSelectSeekStep,
                    )
                }

                // 3. Default Video Decoder Mode section
                item(key = "decoder_section") {
                    DecoderModeSection(
                        currentMode = settings.decoderMode,
                        onSelectMode = onSelectDecoderMode,
                    )
                }

                // 4. Subtitle Background Customization section
                item(key = "subtitle_style_section") {
                    SubtitleStyleSection(
                        subtitleStyle = settings.subtitleStyle,
                        onSelectColor = onSelectSubtitleBackgroundColor,
                        onOpacityChange = onSetSubtitleBackgroundOpacity,
                        onAssOverrideChange = onSetSubtitleAssOverride,
                    )
                }

                item(key = "settings_bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.primaryMuted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun ThemePresetSection(
    activePresetId: String,
    onSelectPreset: (ThemePreset) -> Unit,
) {
    val colors = RaihanexTheme.colors
    SettingsSectionCard(
        icon = Icons.Rounded.Palette,
        title = stringResource(R.string.settings_theme_title),
        description = stringResource(R.string.settings_theme_desc),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePresets.all.forEach { preset ->
                val selected = preset.id == activePresetId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.primaryMuted else colors.surfaceElevated,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) colors.primary else colors.outlineSubtle,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectPreset(preset) }
                        .testTag("settings_theme_${preset.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(preset.tokens.background)
                                .padding(4.dp)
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
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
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
    val focusManager = LocalFocusManager.current
    var customInput by remember { mutableStateOf(currentSeconds.toString()) }
    var showError by remember { mutableStateOf(false) }

    LaunchedEffect(currentSeconds) {
        customInput = currentSeconds.toString()
        showError = false
    }

    val applyCustomValue = {
        val parsed = customInput.trim().toIntOrNull()
        if (parsed != null && parsed in AppSettings.MIN_SEEK_STEP_SECONDS..AppSettings.MAX_SEEK_STEP_SECONDS) {
            showError = false
            onSelectSeconds(parsed)
            focusManager.clearFocus()
        } else {
            showError = true
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.FastForward,
        title = stringResource(R.string.settings_seek_title),
        description = stringResource(R.string.settings_seek_desc),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppSettings.SEEK_STEP_PRESETS.forEach { presetSeconds ->
                    val selected = currentSeconds == presetSeconds
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.primary else colors.surfaceElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) colors.primary else colors.outlineSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                customInput = presetSeconds.toString()
                                showError = false
                                onSelectSeconds(presetSeconds)
                            }
                            .testTag("settings_seek_preset_$presetSeconds"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${presetSeconds}s",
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.outline,
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.textSecondary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primary,
                        errorBorderColor = colors.error,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_seek_custom_input"),
                )

                Button(
                    onClick = applyCustomValue,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .height(48.dp)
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
    SettingsSectionCard(
        icon = Icons.Rounded.Memory,
        title = stringResource(R.string.settings_decoder_title),
        description = stringResource(R.string.settings_decoder_desc),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DecoderMode.entries.forEach { mode ->
                val selected = mode == currentMode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.primaryMuted else colors.surfaceElevated,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) colors.primary else colors.outlineSubtle,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectMode(mode) }
                        .testTag("settings_decoder_${mode.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectMode(mode) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.primary,
                                unselectedColor = colors.textSecondary,
                            ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = mode.displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = colors.surfaceHigh,
                                ) {
                                    Text(
                                        text = "hwdec=${mode.mpvValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.primary else colors.textTertiary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
