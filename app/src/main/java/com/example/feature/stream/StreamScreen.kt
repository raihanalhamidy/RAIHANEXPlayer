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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.raihanexTextFieldColors
import com.example.core.ui.AppEmptyState
import com.example.core.ui.AppErrorBanner
import com.example.core.ui.AppLoadingRow
import com.example.core.ui.AppSectionHeader
import com.example.core.ui.AppTopBar
import com.example.core.ui.FolderRowItem
import com.example.core.ui.MediaRowItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamScreen(
    viewModel: StreamViewModel,
    onOpenMenu: () -> Unit,
    onReturnToLocal: () -> Unit,
    onPlayStream: (url: String, title: String) -> Unit,
) {
    BackHandler(onBack = onReturnToLocal)

    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pullToRefreshState = rememberPullToRefreshState()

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
            AppTopBar(
                title = stringResource(R.string.nav_stream_iptv),
                onOpenMenu = onOpenMenu,
            )
        },
    ) { innerPadding ->
        val canRefreshRemote = uiState.selectedPlaylist?.type == PlaylistSourceType.REMOTE_URL
        PullToRefreshBox(
            isRefreshing = uiState.isLoading,
            onRefresh = {
                if (canRefreshRemote) {
                    viewModel.reloadActivePlaylist()
                }
            },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = uiState.isLoading,
                    containerColor = colors.surfaceElevated,
                    color = colors.primary,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .testTag("stream_pull_to_refresh_box"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = sizes.streamMaxWidth)
                        .testTag("stream_content_list"),
                    contentPadding = PaddingValues(vertical = spacing.sm),
                ) {
                // Compact quick actions row (no heavy hero banner)
                item(key = "stream_quick_actions") {
                    StreamQuickActionsRow(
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
                    HorizontalDivider(
                        thickness = sizes.hairline,
                        color = colors.outlineSubtle,
                    )
                }

                // Inline error banner
                val errorText = uiState.errorMessage
                if (!errorText.isNullOrBlank() && !showImportM3uDialog) {
                    item(key = "stream_error_banner") {
                        AppErrorBanner(
                            message = errorText,
                            onDismiss = { viewModel.clearError() },
                            testTag = "stream_error_banner",
                            dismissTestTag = "stream_error_dismiss_button",
                            modifier = Modifier.padding(
                                horizontal = spacing.screenHorizontal,
                                vertical = spacing.sm,
                            ),
                        )
                    }
                }

                // Vertical saved playlists list (consistent with Local Videos)
                if (uiState.playlists.isNotEmpty()) {
                    item(key = "stream_playlists_header") {
                        Spacer(modifier = Modifier.height(spacing.xs))
                        AppSectionHeader(
                            title = stringResource(R.string.stream_section_playlists),
                            trailingLabel = uiState.playlists.size.toString(),
                        )
                    }

                    itemsIndexed(
                        items = uiState.playlists,
                        key = { _, playlist -> "playlist_${playlist.id}" },
                    ) { index, playlist ->
                        val sourceLabel = if (playlist.type == PlaylistSourceType.REMOTE_URL) {
                            stringResource(R.string.stream_playlist_source_url)
                        } else {
                            stringResource(R.string.stream_playlist_source_file)
                        }
                        FolderRowItem(
                            title = playlist.name,
                            subtitle = "$sourceLabel · ${playlist.channelCount}",
                            icon = Icons.Rounded.PlaylistPlay,
                            selected = playlist.id == uiState.selectedPlaylistId,
                            showChevron = false,
                            onClick = { viewModel.selectPlaylist(playlist) },
                            testTag = "playlist_card_${playlist.id}",
                            trailingContent = {
                                IconButton(
                                    onClick = { viewModel.deletePlaylist(playlist) },
                                    modifier = Modifier.testTag("playlist_delete_${playlist.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(
                                            R.string.stream_action_delete_playlist,
                                        ),
                                        tint = colors.error,
                                        modifier = Modifier.size(sizes.iconSm),
                                    )
                                }
                            },
                        )
                        if (index < uiState.playlists.lastIndex) {
                            HorizontalDivider(
                                thickness = sizes.hairline,
                                color = colors.outlineSubtle,
                                modifier = Modifier.padding(horizontal = spacing.rowHorizontal),
                            )
                        }
                    }

                    item(key = "stream_playlists_divider") {
                        HorizontalDivider(
                            thickness = sizes.hairline,
                            color = colors.outlineSubtle,
                        )
                    }
                }

                // Loading indicator
                if (uiState.isLoading) {
                    item(key = "stream_loading") {
                        AppLoadingRow(
                            message = stringResource(R.string.stream_loading_playlist),
                        )
                    }
                }

                // Empty state when no playlists saved
                if (uiState.playlists.isEmpty() && !uiState.isLoading) {
                    item(key = "stream_empty_playlists") {
                        AppEmptyState(
                            icon = Icons.Rounded.LiveTv,
                            title = stringResource(R.string.stream_empty_playlists_title),
                        )
                    }
                }

                // Search bar, category filters, and vertical channel list
                if (uiState.channels.isNotEmpty()) {
                    item(key = "stream_search_and_categories") {
                        Column(
                            modifier = Modifier.padding(top = spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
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
                                        modifier = Modifier.size(sizes.iconMd),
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
                                                contentDescription = stringResource(
                                                    R.string.stream_search_clear_cd,
                                                ),
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(sizes.iconSm),
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(radii.lg),
                                colors = raihanexTextFieldColors(
                                    unfocusedBorderColor = colors.outlineSubtle,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.screenHorizontal)
                                    .testTag("stream_search_input"),
                            )

                            val categories = uiState.categories
                            if (categories.size > 1) {
                                LazyRow(
                                    contentPadding = PaddingValues(
                                        horizontal = spacing.screenHorizontal,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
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

                            AppSectionHeader(
                                title = stringResource(R.string.stream_section_channels),
                                trailingLabel = uiState.filteredChannels.size.toString(),
                            )
                        }
                    }

                    val filtered = uiState.filteredChannels
                    if (filtered.isEmpty()) {
                        item(key = "stream_empty_channels") {
                            AppEmptyState(
                                icon = Icons.Rounded.LiveTv,
                                title = stringResource(R.string.stream_empty_channels_title),
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = filtered,
                            key = { _, channel -> channel.id },
                        ) { index, channel ->
                            MediaRowItem(
                                title = channel.name,
                                metadata = channel.group,
                                onClick = { onPlayStream(channel.streamUrl, channel.name) },
                                testTag = "stream_channel_card_${channel.id}",
                                leadingContent = {
                                    ChannelLogoThumbnail(
                                        logoUrl = channel.logoUrl,
                                        contentDescription = channel.name,
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.action_play),
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(sizes.iconMd),
                                    )
                                },
                            )
                            if (index < filtered.lastIndex) {
                                HorizontalDivider(
                                    thickness = sizes.hairline,
                                    color = colors.outlineSubtle,
                                    modifier = Modifier.padding(horizontal = spacing.rowHorizontal),
                                )
                            }
                        }
                    }
                }

                item(key = "stream_bottom_spacer") {
                    Spacer(modifier = Modifier.height(spacing.lg))
                }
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
private fun StreamQuickActionsRow(
    onOpenDirectUrl: () -> Unit,
    onOpenImportM3u: () -> Unit,
    onOpenLocalM3u: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = spacing.screenHorizontal,
                vertical = spacing.md,
            ),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Button(
            onClick = onOpenDirectUrl,
            shape = RoundedCornerShape(radii.lg),
            contentPadding = PaddingValues(horizontal = spacing.sm),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
            modifier = Modifier
                .weight(1f)
                .height(sizes.buttonHeight)
                .testTag("stream_open_direct_url_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                modifier = Modifier.size(sizes.iconSm),
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = stringResource(R.string.stream_action_direct_url),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        OutlinedButton(
            onClick = onOpenImportM3u,
            shape = RoundedCornerShape(radii.lg),
            contentPadding = PaddingValues(horizontal = spacing.sm),
            border = BorderStroke(sizes.hairline, colors.outline),
            modifier = Modifier
                .weight(1f)
                .height(sizes.buttonHeight)
                .testTag("stream_import_url_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlaylistAdd,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(sizes.iconSm),
            )
            Spacer(modifier = Modifier.width(spacing.xs))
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
            shape = RoundedCornerShape(radii.lg),
            contentPadding = PaddingValues(horizontal = spacing.sm),
            border = BorderStroke(sizes.hairline, colors.outline),
            modifier = Modifier
                .weight(1f)
                .height(sizes.buttonHeight)
                .testTag("stream_import_file_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(sizes.iconSm),
            )
            Spacer(modifier = Modifier.width(spacing.xs))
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

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Box(
        modifier = Modifier
            .height(sizes.minTouchTarget)
            .clip(RoundedCornerShape(radii.pill))
            .clickable(onClick = onClick)
            .testTag("stream_category_chip_$label"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(radii.pill),
            color = if (selected) colors.primary else RaihanexOverlayColors.transparent,
            border = BorderStroke(
                sizes.hairline,
                if (selected) colors.primary else colors.outline,
            ),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onPrimary else colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(
                    horizontal = sizes.pillHorizontalPadding,
                    vertical = sizes.pillVerticalPadding,
                ),
            )
        }
    }
}

@Composable
private fun ChannelLogoThumbnail(
    logoUrl: String?,
    contentDescription: String,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Box(
        modifier = Modifier
            .size(sizes.channelLogoSize)
            .clip(RoundedCornerShape(radii.md))
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(spacing.xs),
                loading = { ChannelLogoFallback() },
                error = { ChannelLogoFallback() },
            )
        } else {
            ChannelLogoFallback()
        }
    }
}

@Composable
private fun ChannelLogoFallback() {
    val colors = RaihanexTheme.colors
    val sizes = RaihanexTheme.sizes
    Icon(
        imageVector = Icons.Rounded.Tv,
        contentDescription = null,
        tint = colors.textTertiary,
        modifier = Modifier.size(sizes.iconMd),
    )
}
