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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.player.MediaTrack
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
    var activeTab by remember { mutableStateOf(TrackSheetTab.SUBTITLE) }

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dim scrim to dismiss on outside tap
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        // Slide-in side panel
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Surface(
                color = colors.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                border = BorderStroke(1.dp, colors.outlineSubtle),
                modifier = Modifier
                    .width(340.dp)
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
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    // Header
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
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Tabs: Audio | Subtitle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = colors.outlineSubtle)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (activeTab) {
                            TrackSheetTab.AUDIO -> {
                                if (audioTracks.isEmpty()) {
                                    item(key = "empty_audio") {
                                        EmptyTrackMessage(stringResource(R.string.player_tracks_empty_audio))
                                    }
                                } else {
                                    items(audioTracks, key = { "audio_${it.id}" }) { track ->
                                        TrackRowItem(
                                            title = track.displayLabel,
                                            subtitle = track.metadataLabel,
                                            selected = track.id == selectedAudioTrackId || track.selected,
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
                                // Option to turn subtitles OFF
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
                                        EmptyTrackMessage(stringResource(R.string.player_tracks_empty_sub))
                                    }
                                } else {
                                    items(subtitleTracks, key = { "sub_${it.id}" }) { track ->
                                        TrackRowItem(
                                            title = track.displayLabel,
                                            subtitle = track.metadataLabel,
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.primaryMuted else colors.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineSubtle),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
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
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primaryMuted else colors.surfaceElevated,
        border = BorderStroke(
            1.dp,
            if (selected) colors.primary else colors.outlineSubtle,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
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
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyTrackMessage(message: String) {
    val colors = RaihanexTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}
