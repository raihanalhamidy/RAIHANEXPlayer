package com.example.feature.local

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.data.SafUriHelper
import com.example.core.player.formatDurationMillis
import com.example.core.player.formatFileSize
import com.example.core.theme.RaihanexTheme
import com.example.core.ui.AppEmptyState
import com.example.core.ui.AppErrorBanner
import com.example.core.ui.AppLoadingRow
import com.example.core.ui.AppSectionHeader
import com.example.core.ui.AppTopBar
import com.example.core.ui.FolderRowItem
import com.example.core.ui.MediaRowItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalVideosScreen(
    viewModel: LocalVideosViewModel,
    onOpenMenu: () -> Unit,
    onPlayVideo: (uri: Uri, title: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val pullToRefreshState = rememberPullToRefreshState()

    var hasAutoRequestedPermission by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = uiState.isInVideoList) {
        viewModel.returnToFolders()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onPermissionResult(granted)
    }

    // Auto-launch the media permission prompt once per session when not yet granted
    LaunchedEffect(uiState.permissionState) {
        if (uiState.permissionState == MediaPermissionState.Denied && !hasAutoRequestedPermission) {
            hasAutoRequestedPermission = true
            permissionLauncher.launch(viewModel.requiredMediaPermission())
        }
    }

    val safOpenVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            SafUriHelper.takePersistableReadPermission(context, uri)
            scope.launch {
                val title = viewModel.resolveSafTitle(uri)
                onPlayVideo(uri, title)
            }
        }
    }

    val launchSafPicker = {
        safOpenVideoLauncher.launch(
            arrayOf("video/*", "application/x-matroska", "application/octet-stream"),
        )
    }

    val openAppSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    val topBarTitle = when {
        uiState.selectedFolder != null -> uiState.selectedFolder?.name.orEmpty()
        uiState.isShowingAllVideos -> stringResource(R.string.action_all_videos)
        else -> stringResource(R.string.nav_local_videos)
    }

    val topBarSubtitle = if (uiState.isInVideoList) {
        stringResource(R.string.local_video_count_format, uiState.visibleVideos.size)
    } else {
        null
    }

    val showPermissionFallback =
        uiState.permissionState == MediaPermissionState.Denied && hasAutoRequestedPermission
    val errorText = uiState.errorMessage
    val isEmptyState = !uiState.isScanning && (
        (uiState.isInVideoList && uiState.visibleVideos.isEmpty()) ||
            (!uiState.isInVideoList && uiState.allVideos.isEmpty())
        )

    Scaffold(
        containerColor = colors.background,
        topBar = {
            AppTopBar(
                title = topBarTitle,
                subtitle = topBarSubtitle,
                onBackClick = if (uiState.isInVideoList) {
                    { viewModel.returnToFolders() }
                } else {
                    null
                },
                onOpenMenu = onOpenMenu,
                actions = {
                    IconButton(
                        onClick = launchSafPicker,
                        modifier = Modifier.testTag("saf_open_video_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = stringResource(R.string.action_open_video_file),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(sizes.iconMd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isScanning,
            onRefresh = { viewModel.refreshPermissionAndScan() },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = uiState.isScanning,
                    containerColor = colors.surfaceElevated,
                    color = colors.primary,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .testTag("local_pull_to_refresh_box"),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (isEmptyState) {
                    // Explicit verticalScroll so swipe-to-refresh works cleanly on the empty state
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = sizes.localMaxWidth)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(vertical = spacing.sm),
                    ) {
                        if (!errorText.isNullOrBlank()) {
                            AppErrorBanner(
                                message = errorText,
                                onRetry = { viewModel.scanLocalVideos() },
                                onDismiss = { viewModel.clearError() },
                                testTag = "local_error_banner",
                                retryTestTag = "local_error_retry_button",
                                dismissTestTag = "local_error_dismiss_button",
                                modifier = Modifier.padding(
                                    horizontal = spacing.screenHorizontal,
                                    vertical = spacing.sm,
                                ),
                            )
                        }

                        if (showPermissionFallback) {
                            PermissionPromptSection(
                                onGrantClick = {
                                    permissionLauncher.launch(viewModel.requiredMediaPermission())
                                },
                                onOpenSettingsClick = openAppSettings,
                            )
                            HorizontalDivider(
                                thickness = sizes.hairline,
                                color = colors.outlineSubtle,
                            )
                        }

                        AppEmptyState(
                            icon = Icons.Rounded.Movie,
                            title = stringResource(R.string.local_empty_title),
                            actionLabel = stringResource(R.string.action_choose_video),
                            actionIcon = Icons.Rounded.FolderOpen,
                            onActionClick = launchSafPicker,
                            actionTestTag = "empty_saf_open_button",
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = sizes.localMaxWidth)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(vertical = spacing.sm),
                    ) {
                        if (!errorText.isNullOrBlank()) {
                            item(key = "local_error_banner") {
                                AppErrorBanner(
                                    message = errorText,
                                    onRetry = { viewModel.scanLocalVideos() },
                                    onDismiss = { viewModel.clearError() },
                                    testTag = "local_error_banner",
                                    retryTestTag = "local_error_retry_button",
                                    dismissTestTag = "local_error_dismiss_button",
                                    modifier = Modifier.padding(
                                        horizontal = spacing.screenHorizontal,
                                        vertical = spacing.sm,
                                    ),
                                )
                            }
                        }

                        if (showPermissionFallback) {
                            item(key = "permission_prompt") {
                                PermissionPromptSection(
                                    onGrantClick = {
                                        permissionLauncher.launch(viewModel.requiredMediaPermission())
                                    },
                                    onOpenSettingsClick = openAppSettings,
                                )
                                HorizontalDivider(
                                    thickness = sizes.hairline,
                                    color = colors.outlineSubtle,
                                )
                            }
                        }

                        when {
                            uiState.isScanning -> {
                                item(key = "loading_state") {
                                    AppLoadingRow(message = stringResource(R.string.local_scanning))
                                }
                            }

                            uiState.isInVideoList -> {
                                val videos = uiState.visibleVideos
                                itemsIndexed(
                                    items = videos,
                                    key = { _, item -> item.id },
                                ) { index, video ->
                                    val metadataParts = buildList {
                                        video.resolutionTag?.let { add(it) }
                                        add(formatFileSize(video.sizeBytes))
                                        if (uiState.isShowingAllVideos) {
                                            add(video.folderName)
                                        }
                                    }
                                    MediaRowItem(
                                        title = video.title,
                                        metadata = metadataParts.joinToString(" · "),
                                        durationLabel = video.durationMillis
                                            .takeIf { it > 0L }
                                            ?.let { formatDurationMillis(it) },
                                        onClick = { onPlayVideo(video.uri, video.title) },
                                        testTag = "video_item_${video.id}",
                                    )
                                    if (index < videos.lastIndex) {
                                        HorizontalDivider(
                                            thickness = sizes.hairline,
                                            color = colors.outlineSubtle,
                                            modifier = Modifier.padding(
                                                horizontal = spacing.rowHorizontal,
                                            ),
                                        )
                                    }
                                }
                            }

                            else -> {
                                // Compact "Semua Video" row at the top of the vertical folder list
                                item(key = "folder_all_videos") {
                                    FolderRowItem(
                                        title = stringResource(R.string.action_all_videos),
                                        subtitle = stringResource(
                                            R.string.local_video_count_format,
                                            uiState.allVideos.size,
                                        ),
                                        icon = Icons.Rounded.VideoLibrary,
                                        showChevron = false,
                                        onClick = { viewModel.openAllVideos() },
                                        testTag = "folder_row_all_videos",
                                    )
                                    HorizontalDivider(
                                        thickness = sizes.hairline,
                                        color = colors.outlineSubtle,
                                    )
                                }

                                if (uiState.folders.isNotEmpty()) {
                                    item(key = "folders_header") {
                                        Spacer(modifier = Modifier.height(spacing.xs))
                                        AppSectionHeader(
                                            title = stringResource(R.string.local_section_folders_minimal),
                                            trailingLabel = uiState.folders.size.toString(),
                                        )
                                    }

                                    itemsIndexed(
                                        items = uiState.folders,
                                        key = { _, folder -> folder.id },
                                    ) { index, folder ->
                                        FolderRowItem(
                                            title = folder.name,
                                            subtitle = stringResource(
                                                R.string.local_video_count_format,
                                                folder.videoCount,
                                            ),
                                            icon = Icons.Rounded.Folder,
                                            showChevron = false,
                                            onClick = { viewModel.selectFolder(folder.id) },
                                            testTag = "folder_row_${folder.id}",
                                        )
                                        if (index < uiState.folders.lastIndex) {
                                            HorizontalDivider(
                                                thickness = sizes.hairline,
                                                color = colors.outlineSubtle,
                                                modifier = Modifier.padding(
                                                    horizontal = spacing.rowHorizontal,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(spacing.lg))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPromptSection(
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = spacing.screenHorizontal,
                vertical = spacing.lg,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(
            text = stringResource(R.string.local_permission_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = onGrantClick,
                shape = RoundedCornerShape(radii.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(sizes.buttonHeight)
                    .testTag("grant_media_permission_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_grant_permission),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onOpenSettingsClick,
                shape = RoundedCornerShape(radii.lg),
                border = BorderStroke(sizes.hairline, colors.outline),
                modifier = Modifier
                    .height(sizes.buttonHeight)
                    .testTag("open_app_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.action_open_app_settings),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(sizes.iconSm),
                )
            }
        }
    }
}
