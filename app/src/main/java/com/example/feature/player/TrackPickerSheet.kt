package com.example.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.core.player.MediaTrack
import com.example.core.player.TrackType
import com.example.core.theme.RaihanexAlpha
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme

private enum class TrackSheetTab {
    AUDIO,
    SUBTITLE,
}

/**
 * Lightweight right-docked overlay sheet for switching libmpv Audio and Subtitle tracks
 * without leaving fullscreen landscape playback.
 */
@Composable
fun TrackPickerOverlay(
    visible: Boolean,
    audioTracks: List<MediaTrack>,
    subtitleTracks: List<MediaTrack>,
    selectedAudioTrackId: Int?,
    selectedSubtitleTrackId: Int?,
    onSelectAudioTrack: (Int) -> Unit,
    onSelectSubtitleTrack: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii
    var activeTab by remember { mutableStateOf(TrackSheetTab.SUBTITLE) }

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = RaihanexAlpha.sheetScrim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Surface(
                color = colors.surface.copy(alpha = RaihanexAlpha.sheetSurface),
                shape = RoundedCornerShape(
                    topStart = radii.xxl,
                    bottomStart = radii.xxl,
                ),
                border = BorderStroke(sizes.hairline, colors.outlineSubtle),
                modifier = Modifier
                    .width(sizes.trackSheetWidth)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* consume taps inside sheet */ },
                    )
                    .testTag("track_picker_sheet"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .padding(
                            horizontal = spacing.lg,
                            vertical = spacing.md,
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.player_tracks_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("track_picker_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_back),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(sizes.iconMd),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.sm))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        TrackTabPill(
                            icon = Icons.Rounded.Audiotrack,
                            label = "${stringResource(R.string.player_tracks_audio_tab)} (${audioTracks.size})",
                            selected = activeTab == TrackSheetTab.AUDIO,
                            onClick = { activeTab = TrackSheetTab.AUDIO },
                            testTag = "track_tab_audio",
                            modifier = Modifier.weight(1f),
                        )
                        TrackTabPill(
                            icon = Icons.Rounded.Subtitles,
                            label = "${stringResource(R.string.player_tracks_subtitle_tab)} (${subtitleTracks.size})",
                            selected = activeTab == TrackSheetTab.SUBTITLE,
                            onClick = { activeTab = TrackSheetTab.SUBTITLE },
                            testTag = "track_tab_subtitle",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.md))
                    HorizontalDivider(
                        thickness = sizes.hairline,
                        color = colors.outlineSubtle,
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        when (activeTab) {
                            TrackSheetTab.AUDIO -> {
                                if (audioTracks.isEmpty()) {
                                    item(key = "empty_audio") {
                                        EmptyTrackMessage(
                                            stringResource(R.string.player_tracks_empty_audio),
                                        )
                                    }
                                } else {
                                    items(audioTracks, key = { "audio_${it.id}" }) { track ->
                                        TrackRowItem(
                                            title = localizedTrackLabel(track),
                                            subtitle = localizedTrackMetadata(track),
                                            selected = track.id == selectedAudioTrackId,
                                            onClick = {
                                                onSelectAudioTrack(track.id)
                                                onDismiss()
                                            },
                                            testTag = "audio_track_${track.id}",
                                        )
                                    }
                                }
                            }

                            TrackSheetTab.SUBTITLE -> {
                                item(key = "subtitle_off") {
                                    TrackRowItem(
                                        title = stringResource(R.string.player_tracks_subtitle_off),
                                        subtitle = "",
                                        selected = selectedSubtitleTrackId == null,
                                        leadingIcon = Icons.Rounded.SubtitlesOff,
                                        onClick = {
                                            onSelectSubtitleTrack(null)
                                            onDismiss()
                                        },
                                        testTag = "subtitle_track_off",
                                    )
                                }

                                if (subtitleTracks.isEmpty()) {
                                    item(key = "empty_sub") {
                                        EmptyTrackMessage(
                                            stringResource(R.string.player_tracks_empty_sub),
                                        )
                                    }
                                } else {
                                    items(subtitleTracks, key = { "sub_${it.id}" }) { track ->
                                        TrackRowItem(
                                            title = localizedTrackLabel(track),
                                            subtitle = localizedTrackMetadata(track),
                                            selected = track.id == selectedSubtitleTrackId,
                                            onClick = {
                                                onSelectSubtitleTrack(track.id)
                                                onDismiss()
                                            },
                                            testTag = "subtitle_track_${track.id}",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackTabPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Surface(
        shape = RoundedCornerShape(radii.md),
        color = if (selected) colors.primaryMuted else RaihanexOverlayColors.transparent,
        border = BorderStroke(
            sizes.hairline,
            if (selected) colors.primary.copy(alpha = RaihanexAlpha.activeBorder) else colors.outlineSubtle,
        ),
        modifier = modifier
            .height(sizes.minTouchTarget)
            .clip(RoundedCornerShape(radii.md))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(sizes.iconXs),
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TrackRowItem(
    title: String,
    subtitle: String,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radii.lg))
            .background(if (selected) colors.primaryMuted else RaihanexOverlayColors.transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(
                horizontal = spacing.md,
                vertical = spacing.md,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(sizes.iconSm),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(sizes.iconMd),
            )
        }
    }
}

@Composable
private fun EmptyTrackMessage(message: String) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.xxl, horizontal = spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun localizedTrackLabel(track: MediaTrack): String = when {
    track.title.isNotBlank() -> track.title
    track.lang.isNotBlank() -> track.lang.uppercase()
    track.type == TrackType.AUDIO -> stringResource(R.string.player_track_audio_fallback, track.id)
    else -> stringResource(R.string.player_track_subtitle_fallback, track.id)
}

@Composable
private fun localizedTrackMetadata(track: MediaTrack): String {
    val externalLabel = stringResource(R.string.player_track_external)
    val defaultLabel = stringResource(R.string.player_track_default)
    return buildList {
        if (track.title.isNotBlank() && track.lang.isNotBlank()) add(track.lang.uppercase())
        if (track.codec.isNotBlank()) add(track.codec.uppercase())
        if (track.isExternal) add(externalLabel)
        if (track.isDefault) add(defaultLabel)
    }.joinToString(" · ")
}
