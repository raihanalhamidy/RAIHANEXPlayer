package com.example.feature.player

import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.core.player.PlayerQueueItem
import com.example.core.theme.RaihanexAlpha
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme

/**
 * Right-docked overlay sheet displaying videos in the active folder or channels in the
 * active IPTV playlist so the user can switch media without leaving fullscreen playback.
 */
@Composable
fun PlaylistPickerOverlay(
    visible: Boolean,
    queueTitle: String,
    isStream: Boolean,
    items: List<PlayerQueueItem>,
    currentMediaUri: Uri?,
    onSelectItem: (PlayerQueueItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii
    val listState = rememberLazyListState()

    val headerTitle = queueTitle.ifBlank {
        if (isStream) {
            stringResource(R.string.player_playlist_title_channels)
        } else {
            stringResource(R.string.player_playlist_title_videos)
        }
    }

    LaunchedEffect(visible, currentMediaUri, items) {
        if (visible && currentMediaUri != null) {
            val activeIndex = items.indexOfFirst { it.uri == currentMediaUri }
            if (activeIndex >= 0) {
                listState.scrollToItem(activeIndex)
            }
        }
    }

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
                    .testTag("playlist_picker_sheet"),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (items.isNotEmpty()) {
                                Text(
                                    text = "${items.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary,
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("playlist_picker_close_button"),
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
                    HorizontalDivider(
                        thickness = sizes.hairline,
                        color = colors.outlineSubtle,
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))

                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.player_playlist_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { index, item -> "${item.id}_$index" },
                            ) { index, item ->
                                val isActive = item.uri == currentMediaUri
                                PlaylistRowItem(
                                    item = item,
                                    isActive = isActive,
                                    onClick = {
                                        onSelectItem(item)
                                        onDismiss()
                                    },
                                    testTag = "playlist_item_$index",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistRowItem(
    item: PlayerQueueItem,
    isActive: Boolean,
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
            .heightIn(min = sizes.minTouchTarget)
            .clip(RoundedCornerShape(radii.lg))
            .background(if (isActive) colors.primaryMuted else RaihanexOverlayColors.transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(
                horizontal = spacing.md,
                vertical = spacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Icon(
            imageVector = when {
                isActive -> Icons.Rounded.PlayArrow
                item.isStream -> Icons.Rounded.LiveTv
                else -> Icons.Rounded.Movie
            },
            contentDescription = if (isActive) {
                stringResource(R.string.player_playlist_playing)
            } else {
                null
            },
            tint = if (isActive) colors.primary else colors.textSecondary,
            modifier = Modifier.size(sizes.iconMd),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) colors.textPrimary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = if (isActive && item.subtitle.isBlank()) {
                stringResource(R.string.player_playlist_playing)
            } else {
                item.subtitle
            }
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) colors.primary else colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
