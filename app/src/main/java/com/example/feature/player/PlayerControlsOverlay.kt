package com.example.feature.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.data.DecoderMode
import com.example.core.player.VideoScaleMode
import com.example.core.player.formatDurationSeconds
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexAlpha
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.TimecodeTextStyle
import java.util.Locale
import kotlin.math.abs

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
    playbackSpeed: Double,
    videoScaleMode: VideoScaleMode,
    hasActiveSubtitle: Boolean,
    moreMenuExpanded: Boolean,
    seekStepSeconds: Int,
    displayedPositionSeconds: Double,
    durationSeconds: Double,
    displayedProgress: Float,
    bufferedProgress: Float,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleOrientation: () -> Unit,
    onLockScreen: () -> Unit,
    onMoreMenuExpandedChange: (Boolean) -> Unit,
    onToggleDecoder: () -> Unit,
    onCycleScaleMode: () -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenPlaylist: () -> Unit,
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
                    0.26f to RaihanexOverlayColors.scrimMid,
                    0.68f to RaihanexOverlayColors.scrimMid,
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
            moreMenuExpanded = moreMenuExpanded,
            onBack = onBack,
            onEnterPip = onEnterPip,
            onToggleOrientation = onToggleOrientation,
            onLockScreen = onLockScreen,
            onMoreMenuExpandedChange = onMoreMenuExpandedChange,
            onToggleDecoder = onToggleDecoder,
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
            videoScaleMode = videoScaleMode,
            playbackSpeed = playbackSpeed,
            hasActiveSubtitle = hasActiveSubtitle,
            onCycleScaleMode = onCycleScaleMode,
            onCyclePlaybackSpeed = onCyclePlaybackSpeed,
            onOpenTracks = onOpenTracks,
            onOpenPlaylist = onOpenPlaylist,
            onScrubChange = onScrubChange,
            onScrubFinished = onScrubFinished,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = spacing.xxs),
        )
    }
}

/**
 * Top bar:
 * - Left: Back arrow and single-line ellipsized title.
 * - Right (in order): PiP (Mini screen), Rotate, Lock screen, and Overflow (⋮) menu.
 */
@Composable
fun PlayerTopBar(
    title: String,
    decoderMode: DecoderMode,
    moreMenuExpanded: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleOrientation: () -> Unit,
    onLockScreen: () -> Unit,
    onMoreMenuExpandedChange: (Boolean) -> Unit,
    onToggleDecoder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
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
            modifier = Modifier
                .weight(1f)
                .padding(end = spacing.sm),
        )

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

        IconButton(
            onClick = onToggleOrientation,
            modifier = Modifier.testTag("player_rotate_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.ScreenRotation,
                contentDescription = stringResource(R.string.player_rotate_cd),
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconMd),
            )
        }

        IconButton(
            onClick = onLockScreen,
            modifier = Modifier.testTag("player_lock_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.LockOpen,
                contentDescription = stringResource(R.string.player_lock_cd),
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.iconMd),
            )
        }

        Box {
            IconButton(
                onClick = { onMoreMenuExpandedChange(true) },
                modifier = Modifier.testTag("player_more_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.player_more_cd),
                    tint = RaihanexOverlayColors.iconPrimary,
                    modifier = Modifier.size(sizes.iconMd),
                )
            }

            DropdownMenu(
                expanded = moreMenuExpanded,
                onDismissRequest = { onMoreMenuExpandedChange(false) },
                containerColor = colors.surfaceElevated,
                shape = RoundedCornerShape(radii.lg),
                border = BorderStroke(sizes.hairline, colors.outlineSubtle),
                modifier = Modifier.widthIn(min = sizes.playerMenuWidth),
            ) {
                val isSoftware = decoderMode == DecoderMode.SOFTWARE
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = if (isSoftware) colors.warning else colors.textSecondary,
                            modifier = Modifier.size(sizes.iconMd),
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.player_menu_decoder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                    },
                    trailingIcon = {
                        Surface(
                            shape = RoundedCornerShape(radii.pill),
                            color = if (isSoftware) {
                                colors.warning.copy(alpha = RaihanexAlpha.errorBackground)
                            } else {
                                colors.primaryMuted
                            },
                            border = BorderStroke(
                                width = sizes.hairline,
                                color = if (isSoftware) {
                                    colors.warning.copy(alpha = RaihanexAlpha.warningBorder)
                                } else {
                                    colors.primary.copy(alpha = RaihanexAlpha.activeBorder)
                                },
                            ),
                        ) {
                            Text(
                                text = decoderMode.shortBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (isSoftware) colors.warning else colors.primary,
                                modifier = Modifier.padding(
                                    horizontal = sizes.pillHorizontalPadding,
                                    vertical = sizes.badgeVerticalPadding,
                                ),
                            )
                        }
                    },
                    onClick = {
                        onMoreMenuExpandedChange(false)
                        onToggleDecoder()
                    },
                    modifier = Modifier
                        .height(sizes.minTouchTarget)
                        .testTag("player_decoder_toggle_button"),
                )
            }
        }
    }
}

/**
 * Center controls:
 * - Borderless circular arrow rewind/forward icons with duration inside (Material 5/10/30 or custom Canvas arc).
 * - Solid theme-accent Play/Pause circular button in the center.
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
            CircularSeekButton(
                isForward = false,
                seconds = seekStepSeconds,
                onClick = onRewind,
                testTag = "player_rewind_button",
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.primary,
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
            CircularSeekButton(
                isForward = true,
                seconds = seekStepSeconds,
                onClick = onForward,
                testTag = "player_forward_button",
            )
        }
    }
}

@Composable
private fun CircularSeekButton(
    isForward: Boolean,
    seconds: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val sizes = RaihanexTheme.sizes
    val contentDesc = if (isForward) {
        stringResource(R.string.player_forward_dynamic_cd, seconds)
    } else {
        stringResource(R.string.player_rewind_dynamic_cd, seconds)
    }

    val presetIcon: ImageVector? = when (seconds) {
        5 -> if (isForward) Icons.Rounded.Forward5 else Icons.Rounded.Replay5
        10 -> if (isForward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10
        30 -> if (isForward) Icons.Rounded.Forward30 else Icons.Rounded.Replay30
        else -> null
    }

    Box(
        modifier = Modifier
            .size(sizes.playerSeekButton)
            .clip(CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        if (presetIcon != null) {
            // Subtle shadow icon behind crisp white icon for contrast on bright video frames
            Icon(
                imageVector = presetIcon,
                contentDescription = null,
                tint = RaihanexOverlayColors.iconShadow,
                modifier = Modifier
                    .size(sizes.playerSeekIconLarge)
                    .offset(y = sizes.playerSeekShadowOffset),
            )
            Icon(
                imageVector = presetIcon,
                contentDescription = null,
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.playerSeekIconLarge),
            )
        } else {
            CustomCircularSeekArrow(
                isForward = isForward,
                seconds = seconds,
            )
        }
    }
}

@Composable
private fun CustomCircularSeekArrow(
    isForward: Boolean,
    seconds: Int,
) {
    val sizes = RaihanexTheme.sizes
    val label = seconds.toString()
    val fontSize = when {
        label.length >= 3 -> 9.sp
        label.length == 2 -> 11.sp
        else -> 12.sp
    }

    Box(
        modifier = Modifier.size(sizes.playerSeekIconLarge),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = sizes.playerSeekArcInset.toPx()
            val strokePx = sizes.playerSeekArcStroke.toPx()
            val wingPx = sizes.playerSeekArrowWing.toPx()
            val shadowOffsetPx = sizes.playerSeekShadowOffset.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val topCenterX = size.width / 2f
            val topCenterY = inset

            val startAngle = -90f
            val sweepAngle = if (isForward) -285f else 285f

            val arrowPath = Path().apply {
                if (isForward) {
                    moveTo(topCenterX - wingPx, topCenterY - wingPx * 0.85f)
                    lineTo(topCenterX + wingPx * 0.35f, topCenterY)
                    lineTo(topCenterX - wingPx, topCenterY + wingPx * 0.85f)
                } else {
                    moveTo(topCenterX + wingPx, topCenterY - wingPx * 0.85f)
                    lineTo(topCenterX - wingPx * 0.35f, topCenterY)
                    lineTo(topCenterX + wingPx, topCenterY + wingPx * 0.85f)
                }
            }

            // Shadow pass for legibility over bright frames
            val shadowTopLeft = Offset(topLeft.x, topLeft.y + shadowOffsetPx)
            val shadowStroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawArc(
                color = RaihanexOverlayColors.iconShadow,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = shadowTopLeft,
                size = arcSize,
                style = shadowStroke,
            )
            val shadowArrow = Path().apply {
                addPath(arrowPath, Offset(0f, shadowOffsetPx))
            }
            drawPath(
                path = shadowArrow,
                color = RaihanexOverlayColors.iconShadow,
                style = shadowStroke,
            )

            // Crisp foreground arc & arrowhead
            val fgStroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawArc(
                color = RaihanexOverlayColors.iconPrimary,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = fgStroke,
            )
            drawPath(
                path = arrowPath,
                color = RaihanexOverlayColors.iconPrimary,
                style = fgStroke,
            )
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.Bold,
                shadow = Shadow(
                    color = RaihanexOverlayColors.iconShadow,
                    offset = Offset(0f, 1.5f),
                    blurRadius = 3f,
                ),
            ),
            color = RaihanexOverlayColors.textPrimary,
            maxLines = 1,
            modifier = Modifier.offset(y = sizes.playerSeekLabelTopOffset),
        )
    }
}

/**
 * Bottom bar:
 * - Thin seekbar with vertical theme-accent thumb (or LIVE indicator for live streams).
 * - Elapsed time (start) and total duration (end).
 * - Left-aligned pills: Scale, Speed (hidden on LIVE), Subtitle.
 * - Right-aligned icon-only Playlist button.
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
    videoScaleMode: VideoScaleMode,
    playbackSpeed: Double,
    hasActiveSubtitle: Boolean,
    onCycleScaleMode: () -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val safePosition = if (displayedPositionSeconds.isFinite()) {
        displayedPositionSeconds.coerceAtLeast(0.0)
    } else {
        0.0
    }
    val safeDuration = if (durationSeconds.isFinite()) {
        durationSeconds.coerceAtLeast(0.0)
    } else {
        0.0
    }

    val scaleLabel = when (videoScaleMode) {
        VideoScaleMode.FIT -> stringResource(R.string.player_scale_fit)
        VideoScaleMode.CROP -> stringResource(R.string.player_scale_crop)
        VideoScaleMode.STRETCH -> stringResource(R.string.player_scale_stretch)
    }
    val speedLabel = formatPlaybackSpeed(playbackSpeed)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
    ) {
        if (isLiveStream) {
            Row(
                modifier = Modifier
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
                if (safePosition > 0.0) {
                    Text(
                        text = formatDurationSeconds(safePosition),
                        style = TimecodeTextStyle,
                        color = RaihanexOverlayColors.textSecondary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text(
                    text = formatDurationSeconds(safePosition),
                    style = TimecodeTextStyle,
                    color = RaihanexOverlayColors.textPrimary,
                )

                ThinVideoSeekbar(
                    progress = displayedProgress,
                    bufferedProgress = bufferedProgress,
                    enabled = safeDuration > 0.0,
                    activeTrackColor = colors.primary,
                    bufferedTrackColor = RaihanexOverlayColors.seekbarBuffered,
                    inactiveTrackColor = RaihanexOverlayColors.seekbarInactive,
                    onValueChange = onScrubChange,
                    onValueChangeFinished = onScrubFinished,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("player_seekbar"),
                )

                Text(
                    text = formatDurationSeconds(safeDuration),
                    style = TimecodeTextStyle,
                    color = RaihanexOverlayColors.textSecondary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                PlayerActionPill(
                    label = scaleLabel,
                    icon = Icons.Rounded.AspectRatio,
                    contentDesc = stringResource(R.string.player_scale_cd, scaleLabel),
                    highlighted = videoScaleMode != VideoScaleMode.FIT,
                    onClick = onCycleScaleMode,
                    testTag = "player_scale_button",
                )

                if (!isLiveStream) {
                    PlayerActionPill(
                        label = speedLabel,
                        icon = null,
                        contentDesc = stringResource(R.string.player_speed_cd, speedLabel),
                        highlighted = abs(playbackSpeed - 1.0) >= 0.05,
                        useMonospace = true,
                        onClick = onCyclePlaybackSpeed,
                        testTag = "player_speed_button",
                    )
                }

                PlayerActionPill(
                    label = stringResource(R.string.player_subtitle_short),
                    icon = Icons.Rounded.Subtitles,
                    contentDesc = stringResource(R.string.player_tracks_button),
                    highlighted = hasActiveSubtitle,
                    onClick = onOpenTracks,
                    testTag = "player_tracks_button",
                )
            }

            IconButton(
                onClick = onOpenPlaylist,
                modifier = Modifier.testTag("player_playlist_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = stringResource(R.string.player_playlist_cd),
                    tint = RaihanexOverlayColors.iconPrimary,
                    modifier = Modifier.size(sizes.iconLg),
                )
            }
        }
    }
}

@Composable
private fun PlayerActionPill(
    label: String,
    icon: ImageVector?,
    contentDesc: String,
    highlighted: Boolean,
    useMonospace: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Box(
        modifier = Modifier
            .height(sizes.minTouchTarget)
            .semantics { contentDescription = contentDesc }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(radii.pill),
            color = RaihanexOverlayColors.pillFill,
            border = BorderStroke(
                width = sizes.hairline,
                color = if (highlighted) {
                    colors.primary.copy(alpha = RaihanexAlpha.activeBorder)
                } else {
                    RaihanexOverlayColors.pillBorder
                },
            ),
            modifier = Modifier.height(sizes.playerPillVisualHeight),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = sizes.playerPillHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (highlighted) colors.primary else RaihanexOverlayColors.iconPrimary,
                        modifier = Modifier.size(sizes.iconXs),
                    )
                }
                Text(
                    text = label,
                    style = if (useMonospace) {
                        MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    color = if (highlighted) colors.primary else RaihanexOverlayColors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Minimal compact unlock button shown while screen lock mode is active.
 */
@Composable
fun PlayerUnlockButton(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val sizes = RaihanexTheme.sizes
    val spacing = RaihanexTheme.spacing

    Box(
        modifier = modifier
            .displayCutoutPadding()
            .padding(
                horizontal = spacing.playerHorizontal,
                vertical = spacing.playerVertical,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(sizes.minTouchTarget)
                .clip(CircleShape)
                .clickable(onClick = onUnlock)
                .testTag("player_unlock_button"),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = RaihanexOverlayColors.unlockButtonFill,
                border = BorderStroke(
                    width = sizes.hairline,
                    color = colors.primary.copy(alpha = RaihanexAlpha.activeBorder),
                ),
                modifier = Modifier.size(sizes.playerLockButtonVisualSize),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.player_unlock_cd),
                        tint = colors.primary,
                        modifier = Modifier.size(sizes.iconMd),
                    )
                }
            }
        }
    }
}

/**
 * Brief subtle center Play/Pause icon flashed on double-tap gestures when controls are hidden.
 */
@Composable
fun DoubleTapFeedbackBadge(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val sizes = RaihanexTheme.sizes

    Surface(
        shape = CircleShape,
        color = RaihanexOverlayColors.doubleTapFeedbackFill,
        modifier = modifier
            .size(sizes.playerFeedbackCircle)
            .testTag("player_double_tap_feedback"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = null,
                tint = RaihanexOverlayColors.iconShadow,
                modifier = Modifier
                    .size(sizes.playerFeedbackIcon)
                    .offset(y = sizes.playerSeekShadowOffset),
            )
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = null,
                tint = RaihanexOverlayColors.iconPrimary,
                modifier = Modifier.size(sizes.playerFeedbackIcon),
            )
        }
    }
}

/**
 * Compact '2x' speed boost indicator displayed at top-center while holding the screen.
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
 * Responsive custom thin seekbar with vertical accent bar thumb and minimum 48.dp touch target.
 */
@Composable
private fun ThinVideoSeekbar(
    progress: Float,
    bufferedProgress: Float,
    enabled: Boolean,
    activeTrackColor: Color,
    bufferedTrackColor: Color,
    inactiveTrackColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = RaihanexTheme.sizes
    var dragging by remember { mutableStateOf(false) }
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) sizes.seekbarVerticalThumbWidthDrag else sizes.seekbarVerticalThumbWidthIdle,
        animationSpec = spring(),
        label = "seekbar_thumb_width",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (dragging) sizes.seekbarVerticalThumbHeightDrag else sizes.seekbarVerticalThumbHeightIdle,
        animationSpec = spring(),
        label = "seekbar_thumb_height",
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
                .height(sizes.seekbarDragHaloHeight),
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

            val thumbWidthPx = thumbWidth.toPx()
            val thumbHeightPx = thumbHeight.toPx()
            val thumbCornerPx = sizes.seekbarThumbCornerRadius.toPx()
            val centerY = size.height / 2f
            val thumbCenterX = activeWidth.coerceIn(
                thumbWidthPx / 2f,
                (widthPx - thumbWidthPx / 2f).coerceAtLeast(thumbWidthPx / 2f),
            )

            if (dragging) {
                val haloWidthPx = sizes.seekbarDragHaloWidth.toPx()
                val haloHeightPx = sizes.seekbarDragHaloHeight.toPx()
                drawRoundRect(
                    color = activeTrackColor.copy(alpha = RaihanexAlpha.overlayTrackActiveHalo),
                    topLeft = Offset(thumbCenterX - haloWidthPx / 2f, centerY - haloHeightPx / 2f),
                    size = Size(haloWidthPx, haloHeightPx),
                    cornerRadius = CornerRadius(haloWidthPx / 2f, haloWidthPx / 2f),
                )
            }

            drawRoundRect(
                color = activeTrackColor,
                topLeft = Offset(thumbCenterX - thumbWidthPx / 2f, centerY - thumbHeightPx / 2f),
                size = Size(thumbWidthPx, thumbHeightPx),
                cornerRadius = CornerRadius(thumbCornerPx, thumbCornerPx),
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

private fun formatPlaybackSpeed(speed: Double): String = when {
    !speed.isFinite() -> "1.0x"
    abs(speed - 0.75) < 0.05 -> "0.75x"
    abs(speed - 1.0) < 0.05 -> "1.0x"
    abs(speed - 1.25) < 0.05 -> "1.25x"
    abs(speed - 1.5) < 0.05 -> "1.5x"
    abs(speed - 2.0) < 0.05 -> "2.0x"
    else -> String.format(Locale.US, "%.2fx", speed).replace(".00x", ".0x")
}
