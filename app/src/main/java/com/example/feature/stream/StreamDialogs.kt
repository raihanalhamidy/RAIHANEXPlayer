package com.example.feature.stream

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.raihanexTextFieldColors

/**
 * Keyboard-safe dialog for direct HTTP/HTTPS stream playback (.m3u8, .ts, etc.).
 * Keeps action buttons strictly outside the scrollable content area so they remain
 * visible above the soft keyboard on small screens.
 */
@Composable
fun DirectStreamUrlDialog(
    onPlayStream: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    var urlInput by rememberSaveable { mutableStateOf("") }
    var titleInput by rememberSaveable { mutableStateOf("") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val invalidUrlMessage = stringResource(R.string.stream_error_invalid_url)
    val defaultTitle = stringResource(R.string.stream_default_direct_title)

    val submit: () -> Unit = {
        val normalizedUrl = M3uParser.normalizeStreamUrlPreservingPipe(urlInput)
        if (normalizedUrl == null) {
            validationError = invalidUrlMessage
        } else {
            validationError = null
            val resolvedTitle = titleInput.trim().ifBlank {
                M3uParser.deriveTitleFromUrl(normalizedUrl.substringBefore('|'), defaultTitle)
            }
            onPlayStream(normalizedUrl, resolvedTitle)
        }
    }

    KeyboardSafeDialogContainer(
        icon = Icons.Rounded.Link,
        title = stringResource(R.string.stream_direct_dialog_title),
        onDismiss = onDismiss,
        scrollableContent = {
            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    if (validationError != null) validationError = null
                },
                label = { Text(stringResource(R.string.stream_direct_url_label)) },
                placeholder = { Text(stringResource(R.string.stream_direct_url_placeholder)) },
                singleLine = true,
                isError = validationError != null,
                supportingText = validationError?.let { errorText ->
                    {
                        Text(
                            text = errorText,
                            color = colors.error,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                colors = raihanexTextFieldColors(),
                shape = RoundedCornerShape(radii.lg),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("direct_stream_url_input"),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text(stringResource(R.string.stream_direct_title_label)) },
                placeholder = { Text(stringResource(R.string.stream_direct_title_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                colors = raihanexTextFieldColors(),
                shape = RoundedCornerShape(radii.lg),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("direct_stream_title_input"),
            )
        },
        actions = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(radii.lg),
                border = BorderStroke(sizes.hairline, colors.outline),
                modifier = Modifier
                    .weight(1f)
                    .height(sizes.buttonHeight)
                    .testTag("direct_stream_cancel_button"),
            ) {
                Text(
                    text = stringResource(R.string.stream_action_cancel),
                    color = colors.textPrimary,
                )
            }
            Button(
                onClick = submit,
                shape = RoundedCornerShape(radii.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(sizes.buttonHeight)
                    .testTag("direct_stream_play_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.iconSm),
                )
                Spacer(modifier = Modifier.size(spacing.xs))
                Text(text = stringResource(R.string.stream_action_play_now))
            }
        },
    )
}

/**
 * Keyboard-safe dialog for importing a remote M3U/M3U8 playlist by HTTP/HTTPS URL.
 * Action buttons sit outside the scrollable body so they remain accessible above the IME.
 */
@Composable
fun ImportM3uDialog(
    isLoading: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onImport: (name: String, url: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    var nameInput by rememberSaveable { mutableStateOf("") }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val invalidUrlMessage = stringResource(R.string.stream_error_invalid_url)
    val emptyNameMessage = stringResource(R.string.stream_error_empty_name)
    val displayedError = localError ?: errorMessage

    val submit: () -> Unit = {
        if (!isLoading) {
            val trimmedName = nameInput.trim()
            val trimmedUrl = urlInput.trim()
            when {
                trimmedName.isEmpty() -> localError = emptyNameMessage
                !M3uParser.isValidHttpUrl(trimmedUrl) -> localError = invalidUrlMessage
                else -> {
                    localError = null
                    onImport(trimmedName, trimmedUrl)
                }
            }
        }
    }

    KeyboardSafeDialogContainer(
        icon = Icons.Rounded.PlaylistAdd,
        title = stringResource(R.string.stream_import_dialog_title),
        onDismiss = {
            if (!isLoading) onDismiss()
        },
        scrollableContent = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    localError = null
                    if (errorMessage != null) onClearError()
                },
                label = { Text(stringResource(R.string.stream_import_name_label)) },
                placeholder = { Text(stringResource(R.string.stream_import_name_placeholder)) },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = raihanexTextFieldColors(),
                shape = RoundedCornerShape(radii.lg),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_m3u_name_input"),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    localError = null
                    if (errorMessage != null) onClearError()
                },
                label = { Text(stringResource(R.string.stream_import_url_label)) },
                placeholder = { Text(stringResource(R.string.stream_import_url_placeholder)) },
                singleLine = true,
                enabled = !isLoading,
                isError = displayedError != null,
                supportingText = displayedError?.let { msg ->
                    {
                        Text(
                            text = msg,
                            color = colors.error,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                colors = raihanexTextFieldColors(),
                shape = RoundedCornerShape(radii.lg),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_m3u_url_input"),
            )
        },
        actions = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isLoading,
                shape = RoundedCornerShape(radii.lg),
                border = BorderStroke(sizes.hairline, colors.outline),
                modifier = Modifier
                    .weight(1f)
                    .height(sizes.buttonHeight)
                    .testTag("import_m3u_cancel_button"),
            ) {
                Text(
                    text = stringResource(R.string.stream_action_cancel),
                    color = colors.textPrimary,
                )
            }
            Button(
                onClick = submit,
                enabled = !isLoading,
                shape = RoundedCornerShape(radii.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(sizes.buttonHeight)
                    .testTag("import_m3u_submit_button"),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.onPrimary,
                        strokeWidth = sizes.progressStroke,
                        modifier = Modifier.size(sizes.iconSm),
                    )
                } else {
                    Text(text = stringResource(R.string.stream_action_import))
                }
            }
        },
    )
}

@Composable
private fun KeyboardSafeDialogContainer(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit,
    scrollableContent: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(
                    horizontal = spacing.dialogHorizontal,
                    vertical = spacing.dialogVertical,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(radii.xxl),
                color = colors.surfaceElevated,
                border = BorderStroke(sizes.hairline, colors.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = sizes.dialogMaxWidth)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* Consume clicks inside dialog card */ },
                    ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = spacing.xl,
                                end = spacing.sm,
                                top = spacing.md,
                                bottom = spacing.sm,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(sizes.iconMd),
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.stream_action_cancel),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(sizes.iconMd),
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = sizes.hairline,
                        color = colors.outlineSubtle,
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = spacing.xl,
                                vertical = spacing.lg,
                            ),
                    ) {
                        scrollableContent()
                    }

                    HorizontalDivider(
                        thickness = sizes.hairline,
                        color = colors.outlineSubtle,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = spacing.xl,
                                vertical = spacing.md,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        content = actions,
                    )
                }
            }
        }
    }
}
