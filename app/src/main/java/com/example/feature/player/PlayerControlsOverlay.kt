package com.example.feature.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.core.data.DecoderMode
import com.example.core.player.PlayerStatus
import com.example.core.player.formatDurationSeconds
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexAlpha
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.TimecodeTextStyle

/**
 * Fullscreen minimalist player overlay wrapper with thin top/bottom black gradients.
 * Delegates rendering to [PlayerTopBar], [PlayerCenterControls], and [PlayerBottomBar]
 * so each control region can be customized independently.
 */
@Composable
fun PlayerControlsOverlay(
    title: String,
    isLiveStream: Boolean,
    isPlaying: Boolean,
    isEnded: Boolean,
    isBuffering: Boolean,
    isLoading: Boolean,
    decoderMode: DecoderMode,
    hasActiveSubtitle: Boolean,
    seekStepSeconds: Int,
    displayedPositionSeconds: Double,
    durationSeconds: Double,
    displayedProgress: Float,
    bufferedProgress: Float,
    onBack: () -> Unit,
    onToggleDecoder: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenTracks: () -> Unit,
    onSeekBy: (Double) -> Unit,
    onTogglePlayPause: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = RaihanexTheme.spacing

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to RaihanexOverlayColors.scrimTop,
                    0.24f to RaihanexOverlayColors.scrimMid,
                    0.76f to RaihanexOverlayColors.scrimMid,
                    1f to RaihanexOverlayColors.scrimBottom,
                ),
            )
            .displayCutoutPadding()
            .padding(
                horizontal = spacing.playerHorizontal,
                vertical = spacing.playerVertical,
            ),
    ) {
        PlayerTopBar(
            title = title,
            decoderMode = decoderMode,
            hasActiveSubtitle = hasActiveSubtitle,
            onBack = onBack,
            onToggleDecoder = onToggleDecoder,
            onEnterPip = onEnterPip,
            onOpenTracks = onOpenTracks,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        PlayerCenterControls(
            isLiveStream = isLiveStream,
            isPlaying = isPlaying,
            isEnded = isEnded,
            seekStepSeconds = seekStepSeconds,
            onRewind = { onSeekBy(-seekStepSeconds.toDouble()) },
            onForward = { onSeekBy(seekStepSeconds.toDouble()) },
            onTogglePlayPause = onTogglePlayPause,
            modifier = Modifier.align(Alignment.Center),
        )

        PlayerBottomBar(
            isLiveStream = isLiveStream,
            isBuffering = isBuffering,
            isLoading = isLoading,
            displayedPositionSeconds = displayedPositionSeconds,
            durationSeconds = durationSeconds,
            displayedProgress = displayedProgress,
            bufferedProgress = bufferedProgress,
            onScrubChange = onScrubChange,
            onScrubFinished = onScrubFinished,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = spacing.xs),
        )
    }
}

/**
 * Top bar: Back arrow, single-line ellipsized title, and compact HW/SW, PiP, and track actions.
 */
@Composable
fun PlayerTopBar(
    title: String,
    decoderMode: DecoderMode,
    hasActiveSubtitle: Boolean,
    onBack: () -> Unit,
    onToggleDecoder: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenTracks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("player_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconLg),
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = RaihanexOverlayColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        // Compact HW / SW decoder toggle pill (>= 48.dp touch target)
        Box(
            modifier = Modifier
                .height(sizes.minTouchTarget)
                .clickable(onClick = onToggleDecoder)
                .testTag("player_decoder_toggle_button"),
            contentAlignment = Alignment.Center,
        ) {
            val isSoftware = decoderMode == DecoderMode.SOFTWARE
            Surface(
                shape = RoundedCornerShape(radii.pill),
                color = RaihanexOverlayColors.pillFill,
                border = BorderStroke(
                    width = sizes.hairline,
                    color = if (isSoftware) {
                        colors.warning.copy(alpha = RaihanexAlpha.warningBorder)
                    } else {
                        RaihanexOverlayColors.pillBorder
                    },
                ),
            ) {
                Text(
                    text = decoderMode.shortBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isSoftware) colors.warning else RaihanexOverlayColors.textPrimary,
                    modifier = Modifier.padding(
                        horizontal = sizes.pillHorizontalPadding,
                        vertical = sizes.pillVerticalPadding,
                    ),
                )
            }
        }

        // Picture-in-Picture icon (>= 48.dp touch target)
        IconButton(
            onClick = onEnterPip,
            modifier = Modifier.testTag("player_pip_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureInPictureAlt,
                contentDescription = stringResource(R.string.player_pip_cd),
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconMd),
            )
        }

        // Audio & Subtitle picker icon (>= 48.dp touch target)
        IconButton(
            onClick = onOpenTracks,
            modifier = Modifier.testTag("player_tracks_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Subtitles,
                contentDescription = stringResource(R.string.player_tracks_button),
                tint = if (hasActiveSubtitle) colors.primary else RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconLg),
            )
        }
    }
}

/**
 * Center controls: -Xs, proportional Play/Pause, and +Xs with light translucency.
 */
@Composable
fun PlayerCenterControls(
    isLiveStream: Boolean,
    isPlaying: Boolean,
    isEnded: Boolean,
    seekStepSeconds: Int,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.playerCenterGap),
    ) {
        if (!isLiveStream) {
            TranslucentSeekButton(
                isForward = false,
                seconds = seekStepSeconds,
                onClick = onRewind,
                testTag = "player_rewind_button",
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.primary.copy(alpha = RaihanexAlpha.overlayPlayFill),
            modifier = Modifier
                .size(sizes.playerPlayButton)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlayPause)
                .testTag("player_play_pause_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val icon = when {
                    isEnded -> Icons.Rounded.Replay
                    isPlaying -> Icons.Rounded.Pause
                    else -> Icons.Rounded.PlayArrow
                }
                val cd = if (isPlaying) {
                    stringResource(R.string.action_pause)
                } else {
                    stringResource(R.string.action_play)
                }
                Icon(
                    imageVector = icon,
                    contentDescription = cd,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(sizes.playerPlayIcon),
                )
            }
        }

        if (!isLiveStream) {
            TranslucentSeekButton(
                isForward = true,
                seconds = seekStepSeconds,
                onClick = onForward,
                testTag = "player_forward_button",
            )
        }
    }
}

@Composable
private fun TranslucentSeekButton(
    isForward: Boolean,
    seconds: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val sizes = RaihanexTheme.sizes
    val label = if (isForward) {
        stringResource(R.string.player_seek_forward_label, seconds)
    } else {
        stringResource(R.string.player_seek_backward_label, seconds)
    }
    val contentDesc = if (isForward) {
        stringResource(R.string.player_forward_dynamic_cd, seconds)
    } else {
        stringResource(R.string.player_rewind_dynamic_cd, seconds)
    }

    Box(
        modifier = Modifier
            .size(sizes.playerSeekButton)
            .clip(CircleShape)
            .background(RaihanexOverlayColors.seekButtonFill)
            .semantics { contentDescription = contentDesc }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                contentDescription = null,
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.playerSeekIcon),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Medium,
                ),
                color = RaihanexOverlayColors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Bottom bar: elapsed time, responsive thin seekbar, and total duration
 * (or a clean minimal LIVE indicator for live streams).
 */
@Composable
fun PlayerBottomBar(
    isLiveStream: Boolean,
    isBuffering: Boolean,
    isLoading: Boolean,
    displayedPositionSeconds: Double,
    durationSeconds: Double,
    displayedProgress: Float,
    bufferedProgress: Float,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    if (isLiveStream) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(sizes.minTouchTarget)
                .testTag("player_live_status_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(sizes.liveDotSize)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
            Text(
                text = if (isBuffering || isLoading) {
                    stringResource(R.string.player_live_buffering)
                } else {
                    stringResource(R.string.player_live_badge)
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = RaihanexOverlayColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (displayedPositionSeconds > 0.0) {
                Text(
                    text = formatDurationSeconds(displayedPositionSeconds),
                    style = TimecodeTextStyle,
                    color = RaihanexOverlayColors.textSecondary,
                )
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = formatDurationSeconds(displayedPositionSeconds),
                style = TimecodeTextStyle,
                color = RaihanexOverlayColors.textPrimary,
            )

            ThinVideoSeekbar(
                progress = displayedProgress,
                bufferedProgress = bufferedProgress,
                enabled = durationSeconds > 0.0,
                activeTrackColor = colors.primary,
                bufferedTrackColor = RaihanexOverlayColors.seekbarBuffered,
                inactiveTrackColor = RaihanexOverlayColors.seekbarInactive,
                thumbColor = RaihanexOverlayColors.white,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinished,
                modifier = Modifier
                    .weight(1f)
                    .testTag("player_seekbar"),
            )

            Text(
                text = formatDurationSeconds(durationSeconds),
                style = TimecodeTextStyle,
                color = RaihanexOverlayColors.textSecondary,
            )
        }
    }
}

/**
 * Minimal persistent Back & decoder switch row shown while initial loading is in progress.
 */
@Composable
fun PlayerLoadingTopBar(
    decoderMode: DecoderMode,
    onBack: () -> Unit,
    onToggleDecoder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Row(
        modifier = modifier
            .fillMaxWidth()
            .displayCutoutPadding()
            .padding(
                horizontal = spacing.playerHorizontal,
                vertical = spacing.playerVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("player_loading_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconLg),
            )
        }

        Box(
            modifier = Modifier
                .height(sizes.minTouchTarget)
                .clickable(onClick = onToggleDecoder)
                .testTag("player_loading_decoder_button"),
            contentAlignment = Alignment.Center,
        ) {
            val isAutoHw = decoderMode == DecoderMode.AUTO_HW
            Surface(
                shape = RoundedCornerShape(radii.pill),
                color = RaihanexOverlayColors.pillFill,
                border = BorderStroke(
                    width = sizes.hairline,
                    color = if (isAutoHw) {
                        RaihanexOverlayColors.pillBorder
                    } else {
                        colors.warning.copy(alpha = RaihanexAlpha.warningBorder)
                    },
                ),
            ) {
                Text(
                    text = if (isAutoHw) {
                        stringResource(R.string.player_retry_sw_mode)
                    } else {
                        decoderMode.shortBadge
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isAutoHw) RaihanexOverlayColors.textPrimary else colors.warning,
                    modifier = Modifier.padding(
                        horizontal = sizes.pillHorizontalPadding,
                        vertical = sizes.pillVerticalPadding,
                    ),
                )
            }
        }
    }
}

/**
 * Compact 2.0x speed boost indicator displayed at top-center while holding side zones.
 */
@Composable
fun SpeedBoostPill(
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Surface(
        shape = RoundedCornerShape(radii.pill),
        color = RaihanexOverlayColors.pillFill,
        border = BorderStroke(sizes.hairline, RaihanexOverlayColors.pillBorder),
        modifier = modifier.testTag("player_speed_2x_pill"),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = spacing.md,
                vertical = sizes.pillVerticalPadding,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Icon(
                imageVector = Icons.Rounded.FastForward,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(sizes.iconXs),
            )
            Text(
                text = stringResource(R.string.player_speed_2x_badge),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = RaihanexOverlayColors.textPrimary,
            )
        }
    }
}

/**
 * Responsive custom thin seekbar with minimum 48.dp touch target height.
 */
@Composable
private fun ThinVideoSeekbar(
    progress: Float,
    bufferedProgress: Float,
    enabled: Boolean,
    activeTrackColor: Color,
    bufferedTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = RaihanexTheme.sizes
    var dragging by remember { mutableStateOf(false) }
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) sizes.seekbarThumbDragRadius else sizes.seekbarThumbIdleRadius,
        animationSpec = spring(),
        label = "seekbar_thumb_radius",
    )
    val seekbarLabel = stringResource(R.string.player_seekbar_label)

    val safeProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val safeBuffered = if (bufferedProgress.isFinite()) bufferedProgress.coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .height(sizes.minTouchTarget)
            .semantics {
                contentDescription = seekbarLabel
                progressBarRangeInfo = ProgressBarRangeInfo(safeProgress, 0f..1f)
                setProgress { targetValue ->
                    if (!enabled || !targetValue.isFinite()) {
                        false
                    } else {
                        onValueChange(targetValue.coerceIn(0f, 1f))
                        onValueChangeFinished()
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    if (size.width <= 0) return@detectTapGestures
                    val fraction = (offset.x / size.width.toFloat())
                        .takeIf { it.isFinite() }
                        ?.coerceIn(0f, 1f)
                        ?: 0f
                    onValueChange(fraction)
                    onValueChangeFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (size.width <= 0) return@detectHorizontalDragGestures
                        dragging = true
                        val fraction = (offset.x / size.width.toFloat())
                            .takeIf { it.isFinite() }
                            ?.coerceIn(0f, 1f)
                            ?: 0f
                        onValueChange(fraction)
                    },
                    onDragEnd = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (size.width <= 0) return@detectHorizontalDragGestures
                        val fraction = (change.position.x / size.width.toFloat())
                            .takeIf { it.isFinite() }
                            ?.coerceIn(0f, 1f)
                            ?: 0f
                        onValueChange(fraction)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(sizes.seekbarCanvasHeight),
        ) {
            val trackHeightPx = sizes.seekbarTrackHeight.toPx()
            val trackTop = (size.height - trackHeightPx) / 2f
            val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
            val widthPx = size.width

            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, trackTop),
                size = Size(widthPx, trackHeightPx),
                cornerRadius = corner,
            )

            if (safeBuffered > 0f) {
                drawRoundRect(
                    color = bufferedTrackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(widthPx * safeBuffered, trackHeightPx),
                    cornerRadius = corner,
                )
            }

            val activeWidth = widthPx * safeProgress
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(activeWidth, trackHeightPx),
                    cornerRadius = corner,
                )
            }

            val thumbRadiusPx = thumbRadius.toPx()
            val thumbCenter = Offset(
                x = activeWidth.coerceIn(
                    thumbRadiusPx,
                    (widthPx - thumbRadiusPx).coerceAtLeast(thumbRadiusPx),
                ),
                y = size.height / 2f,
            )
            if (dragging) {
                drawCircle(
                    color = activeTrackColor.copy(alpha = RaihanexAlpha.overlayTrackActiveHalo),
                    radius = (thumbRadius + sizes.seekbarDragHaloExpand).toPx(),
                    center = thumbCenter,
                )
            }
            drawCircle(
                color = activeTrackColor,
                radius = thumbRadiusPx,
                center = thumbCenter,
            )
            drawCircle(
                color = thumbColor,
                radius = (thumbRadius - sizes.seekbarThumbInnerInset)
                    .coerceAtLeast(sizes.seekbarThumbMinInnerRadius)
                    .toPx(),
                center = thumbCenter,
            )
        }
    }
}

/**
 * Fullscreen playback error state with quick recovery options.
 */
@Composable
fun PlayerErrorOverlay(
    message: String,
    showSwitchToSw: Boolean,
    onSwitchToSw: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii
    val context = LocalContext.current
    val friendlyMessage = remember(message, context) {
        mapPlayerErrorMessage(context, message)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = RaihanexAlpha.errorOverlayBackground))
            .displayCutoutPadding()
            .padding(spacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(radii.xxl),
            color = colors.surfaceElevated,
            border = BorderStroke(sizes.hairline, colors.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = sizes.playerErrorMaxWidth),
        ) {
            Column(
                modifier = Modifier.padding(spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(sizes.iconXl),
                )
                Text(
                    text = stringResource(R.string.player_error_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = friendlyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        spacing.sm,
                        Alignment.CenterHorizontally,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(radii.lg),
                        border = BorderStroke(sizes.hairline, colors.outline),
                        contentPadding = PaddingValues(horizontal = spacing.lg),
                        modifier = Modifier
                            .height(sizes.buttonHeight)
                            .testTag("player_error_back_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_back),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                    if (showSwitchToSw) {
                        OutlinedButton(
                            onClick = onSwitchToSw,
                            shape = RoundedCornerShape(radii.lg),
                            border = BorderStroke(
                                sizes.hairline,
                                colors.warning.copy(alpha = RaihanexAlpha.warningBorder),
                            ),
                            contentPadding = PaddingValues(horizontal = spacing.lg),
                            modifier = Modifier
                                .height(sizes.buttonHeight)
                                .testTag("player_error_sw_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.player_retry_sw_mode),
                                color = colors.warning,
                                maxLines = 1,
                            )
                        }
                    }
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(radii.lg),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = spacing.lg),
                        modifier = Modifier
                            .height(sizes.buttonHeight)
                            .testTag("player_error_retry_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
