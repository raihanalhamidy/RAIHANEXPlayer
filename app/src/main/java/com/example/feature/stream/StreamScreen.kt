package com.example.feature.stream

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.raihanexTextFieldColors
import com.example.feature.local.RaihanexTopBar
import com.example.feature.local.SectionHeader

@Composable
fun StreamScreen(
    viewModel: StreamViewModel,
    onOpenMenu: () -> Unit,
    onReturnToLocal: () -> Unit,
    onPlayStream: (url: String, title: String) -> Unit,
) {
    BackHandler(onBack = onReturnToLocal)

    val colors = RaihanexTheme.colors
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showDirectUrlDialog by remember { mutableStateOf(false) }
    var showImportM3uDialog by remember { mutableStateOf(false) }

    val safPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalSafPlaylist(uri)
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            RaihanexTopBar(
                title = stringResource(R.string.nav_stream_iptv),
                subtitle = stringResource(R.string.stream_top_subtitle),
                onOpenMenu = onOpenMenu,
                trailingAction = if (uiState.selectedPlaylist != null) {
                    {
                        IconButton(
                            onClick = { viewModel.reloadActivePlaylist() },
                            enabled = !uiState.isLoading,
                            modifier = Modifier.testTag("stream_topbar_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.stream_refresh_cd),
                                tint = colors.textPrimary,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .testTag("stream_content_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Hero & Quick Actions
                item(key = "stream_hero") {
                    StreamHeroCard(
                        playlistCount = uiState.playlists.size,
                        channelCount = uiState.channels.size,
                        onOpenDirectUrl = { showDirectUrlDialog = true },
                        onOpenImportM3u = {
                            viewModel.clearError()
                            showImportM3uDialog = true
                        },
                        onOpenLocalM3u = {
                            safPlaylistLauncher.launch(
                                arrayOf(
                                    "audio/x-mpegurl",
                                    "application/vnd.apple.mpegurl",
                                    "audio/mpegurl",
                                    "text/plain",
                                    "application/octet-stream",
                                    "*/*",
                                ),
                            )
                        },
                    )
                }

                // 2. Inline Error Banner (when not inside import dialog)
                val errorText = uiState.errorMessage
                if (!errorText.isNullOrBlank() && !showImportM3uDialog) {
                    item(key = "stream_error_banner") {
                        StreamErrorBanner(
                            message = errorText,
                            onDismiss = { viewModel.clearError() },
                        )
                    }
                }

                // 3. Saved Playlists section
                if (uiState.playlists.isNotEmpty()) {
                    item(key = "stream_playlists_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = stringResource(R.string.stream_section_playlists),
                                trailingLabel = stringResource(
                                    R.string.stream_playlist_count_format,
                                    uiState.playlists.size,
                                ),
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(
                                    items = uiState.playlists,
                                    key = { it.id },
                                ) { playlist ->
                                    PlaylistSourceCard(
                                        playlist = playlist,
                                        selected = playlist.id == uiState.selectedPlaylistId,
                                        onSelect = { viewModel.selectPlaylist(playlist) },
                                        onReload = { viewModel.reloadPlaylist(playlist) },
                                        onDelete = { viewModel.deletePlaylist(playlist) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Loading indicator
                if (uiState.isLoading) {
                    item(key = "stream_loading") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp),
                                )
                                Text(
                                    text = stringResource(R.string.stream_loading_playlist),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                }

                // 5. Empty state when no playlists saved
                if (uiState.playlists.isEmpty() && !uiState.isLoading) {
                    item(key = "stream_empty_playlists") {
                        StreamEmptyCard(
                            title = stringResource(R.string.stream_empty_playlists_title),
                            description = stringResource(R.string.stream_empty_playlists_desc),
                        )
                    }
                }

                // 6. Search bar & Category filter chips when channels exist
                if (uiState.channels.isNotEmpty()) {
                    item(key = "stream_search_and_categories") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = { viewModel.updateSearchQuery(it) },
                                placeholder = {
                                    Text(stringResource(R.string.stream_search_placeholder))
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = colors.textTertiary,
                                    )
                                },
                                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = { viewModel.updateSearchQuery("") },
                                            modifier = Modifier.testTag("stream_search_clear_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.stream_search_clear_cd),
                                                tint = colors.textSecondary,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = raihanexTextFieldColors(
                                    unfocusedBorderColor = colors.outlineSubtle,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stream_search_input"),
                            )

                            val categories = uiState.categories
                            if (categories.size > 1) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    item(key = "cat_all") {
                                        CategoryChip(
                                            label = stringResource(R.string.stream_all_categories),
                                            selected = uiState.selectedCategory == null,
                                            onClick = { viewModel.selectCategory(null) },
                                        )
                                    }
                                    items(items = categories, key = { it }) { category ->
                                        CategoryChip(
                                            label = category,
                                            selected = uiState.selectedCategory == category,
                                            onClick = { viewModel.selectCategory(category) },
                                        )
                                    }
                                }
                            }

                            SectionHeader(
                                title = stringResource(R.string.stream_section_channels),
                                trailingLabel = stringResource(
                                    R.string.stream_channel_count_format,
                                    uiState.filteredChannels.size,
                                ),
                            )
                        }
                    }

                    val filtered = uiState.filteredChannels
                    if (filtered.isEmpty()) {
                        item(key = "stream_empty_channels") {
                            StreamEmptyCard(
                                title = stringResource(R.string.stream_empty_channels_title),
                                description = stringResource(R.string.stream_empty_channels_desc),
                            )
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { it.id },
                        ) { channel ->
                            StreamChannelCard(
                                channel = channel,
                                onPlay = { onPlayStream(channel.streamUrl, channel.name) },
                            )
                        }
                    }
                }

                item(key = "stream_bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showDirectUrlDialog) {
        DirectStreamUrlDialog(
            onPlayStream = { url, title ->
                showDirectUrlDialog = false
                onPlayStream(url, title)
            },
            onDismiss = { showDirectUrlDialog = false },
        )
    }

    if (showImportM3uDialog) {
        ImportM3uDialog(
            isLoading = uiState.isLoading,
            errorMessage = uiState.errorMessage,
            onClearError = { viewModel.clearError() },
            onImport = { name, url ->
                viewModel.importRemotePlaylist(
                    rawName = name,
                    rawUrl = url,
                    onSuccess = { showImportM3uDialog = false },
                )
            },
            onDismiss = {
                viewModel.clearError()
                showImportM3uDialog = false
            },
        )
    }
}

@Composable
private fun StreamHeroCard(
    playlistCount: Int,
    channelCount: Int,
    onOpenDirectUrl: () -> Unit,
    onOpenImportM3u: () -> Unit,
    onOpenLocalM3u: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.primaryMuted.copy(alpha = 0.55f),
                            colors.surface,
                            colors.surfaceElevated,
                        ),
                    ),
                )
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.surfaceHigh,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = stringResource(R.string.stream_hero_badge),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (playlistCount > 0) {
                        Text(
                            text = stringResource(R.string.stream_channel_count_format, channelCount),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                            color = colors.textSecondary,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.stream_hero_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.stream_hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenDirectUrl,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stream_open_direct_url_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.stream_action_direct_url),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenImportM3u,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        border = BorderStroke(1.dp, colors.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stream_import_url_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.stream_action_import_url),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenLocalM3u,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        border = BorderStroke(1.dp, colors.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stream_import_file_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.stream_action_import_file),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSourceCard(
    playlist: PlaylistSource,
    selected: Boolean,
    onSelect: () -> Unit,
    onReload: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryMuted else colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.primary else colors.outlineSubtle,
        ),
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag("playlist_card_${playlist.id}"),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceHigh,
                ) {
                    Text(
                        text = if (playlist.type == PlaylistSourceType.REMOTE_URL) {
                            stringResource(R.string.stream_playlist_source_url)
                        } else {
                            stringResource(R.string.stream_playlist_source_file)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (selected) colors.primary else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.stream_channel_count_format, playlist.channelCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onReload,
                    modifier = Modifier.testTag("playlist_reload_${playlist.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.stream_action_reload_playlist),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("playlist_delete_${playlist.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.stream_action_delete_playlist),
                        tint = colors.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag("stream_category_chip_$label"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) colors.primary else colors.surface,
            border = BorderStroke(
                1.dp,
                if (selected) colors.primary else colors.outlineSubtle,
            ),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onPrimary else colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun StreamChannelCard(
    channel: StreamChannel,
    onPlay: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPlay)
            .testTag("stream_channel_card_${channel.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Optional channel logo with graceful TV fallback icon
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.outlineSubtle),
                modifier = Modifier.size(48.dp),
            ) {
                if (!channel.logoUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        loading = { ChannelLogoFallback() },
                        error = { ChannelLogoFallback() },
                    )
                } else {
                    ChannelLogoFallback()
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.surfaceHigh,
                    ) {
                        Text(
                            text = channel.group,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.primaryMuted,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelLogoFallback() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Tv,
            contentDescription = null,
            tint = RaihanexTheme.colors.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun StreamErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stream_error_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("stream_error_dismiss_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.stream_action_dismiss_error),
                    tint = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun StreamEmptyCard(
    title: String,
    description: String,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.primaryMuted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LiveTv,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
