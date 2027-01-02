package com.example

import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.data.AppSettings
import com.example.core.player.PlayerQueueItem
import com.example.core.player.PlayerSessionController
import com.example.core.player.formatDurationMillis
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import com.example.feature.local.LocalVideosScreen
import com.example.feature.local.LocalVideosViewModel
import com.example.feature.player.PlayerScreen
import com.example.feature.player.PlayerViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import com.example.feature.stream.StreamScreen
import com.example.feature.stream.StreamViewModel
import kotlinx.coroutines.launch

enum class DrawerDestination {
    LocalVideos,
    StreamIptv,
    Settings,
}

class MainActivity : ComponentActivity() {
    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val settingsViewModel: SettingsViewModel = viewModel()
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

            RaihanexTheme(preset = settings.themePreset) {
                RaihanexApp(
                    settings = settings,
                    settingsViewModel = settingsViewModel,
                    isInPipMode = isInPipMode,
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        // When user closes/swipes away the PiP window, Android exits PiP while Activity is STOPPED.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            PlayerSessionController.engine.pause()
        }
    }

    override fun onStop() {
        if (!isInPictureInPictureMode) {
            PlayerSessionController.engine.pause()
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            PlayerSessionController.stopAndClearSession()
        }
        super.onDestroy()
    }
}

@Composable
private fun RaihanexApp(
    settings: AppSettings,
    settingsViewModel: SettingsViewModel,
    isInPipMode: Boolean,
) {
    val colors = RaihanexTheme.colors
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var currentDestination by remember { mutableStateOf(DrawerDestination.LocalVideos) }
    val activeMedia by PlayerSessionController.activeMedia.collectAsStateWithLifecycle()

    val localViewModel: LocalVideosViewModel = viewModel()
    val streamViewModel: StreamViewModel = viewModel()
    val playerViewModel: PlayerViewModel = viewModel()

    val openDrawer: () -> Unit = {
        scope.launch { drawerState.open() }
    }
    val closeDrawer: () -> Unit = {
        scope.launch { drawerState.close() }
    }

    val allVideosLabel = stringResource(R.string.action_all_videos)
    val currentPlayback = activeMedia
    if (currentPlayback != null) {
        PlayerScreen(
            mediaUri = currentPlayback.uri,
            mediaTitle = currentPlayback.title,
            isStream = currentPlayback.isStream,
            queueTitle = currentPlayback.queueTitle,
            queueItems = currentPlayback.queueItems,
            seekStepSeconds = settings.seekStepSeconds,
            defaultDecoderMode = settings.decoderMode,
            subtitleStyle = settings.subtitleStyle,
            isInPipMode = isInPipMode,
            viewModel = playerViewModel,
            onSelectQueueItem = { item ->
                PlayerSessionController.setActiveMedia(
                    uri = item.uri,
                    title = item.title,
                    isStream = item.isStream,
                    queueTitle = currentPlayback.queueTitle,
                    queueItems = currentPlayback.queueItems,
                )
            },
            onBack = { /* PlayerViewModel.stopAndRelease clears activeMedia */ },
        )
        return
    }

    // Close right drawer with Back press when open
    BackHandler(enabled = drawerState.isOpen) {
        closeDrawer()
    }

    // Wrap ModalNavigationDrawer with LayoutDirection.Rtl so it opens from the RIGHT edge,
    // then restore LayoutDirection.Ltr inside both drawerContent and main content.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = false,
            scrimColor = colors.scrim,
            drawerContent = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    ModalDrawerSheet(
                        drawerContainerColor = colors.surface,
                        drawerContentColor = colors.textPrimary,
                        drawerShape = RoundedCornerShape(
                            topStart = RaihanexTheme.radii.sheet,
                            bottomStart = RaihanexTheme.radii.sheet,
                        ),
                        modifier = Modifier
                            .width(RaihanexTheme.sizes.drawerWidth)
                            .fillMaxHeight(),
                    ) {
                        RightDrawerContent(
                            currentDestination = currentDestination,
                            onSelectDestination = { dest ->
                                currentDestination = dest
                                closeDrawer()
                            },
                            onClose = closeDrawer,
                        )
                    }
                }
            },
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background),
                ) {
                    when (currentDestination) {
                        DrawerDestination.LocalVideos -> {
                            LocalVideosScreen(
                                viewModel = localViewModel,
                                onOpenMenu = openDrawer,
                                onPlayVideo = { uri, title ->
                                    val localState = localViewModel.uiState.value
                                    val inVisibleList = localState.visibleVideos.any { it.uri == uri }
                                    val queueTitle = when {
                                        !inVisibleList -> ""
                                        localState.selectedFolder != null -> localState.selectedFolder!!.name
                                        else -> allVideosLabel
                                    }
                                    val queueItems = if (inVisibleList) {
                                        localState.visibleVideos.map { video ->
                                            PlayerQueueItem(
                                                id = "local_${video.id}",
                                                uri = video.uri,
                                                title = video.title,
                                                subtitle = listOfNotNull(
                                                    video.durationMillis.takeIf { it > 0L }
                                                        ?.let { formatDurationMillis(it) },
                                                    video.resolutionTag,
                                                ).joinToString(" · "),
                                                isStream = false,
                                            )
                                        }
                                    } else {
                                        emptyList()
                                    }
                                    PlayerSessionController.setActiveMedia(
                                        uri = uri,
                                        title = title,
                                        isStream = false,
                                        queueTitle = queueTitle,
                                        queueItems = queueItems,
                                    )
                                },
                            )
                        }

                        DrawerDestination.StreamIptv -> {
                            StreamScreen(
                                viewModel = streamViewModel,
                                onOpenMenu = openDrawer,
                                onReturnToLocal = { currentDestination = DrawerDestination.LocalVideos },
                                onPlayStream = { url, title ->
                                    val trimmed = url.trim()
                                    if (trimmed.isNotEmpty()) {
                                        val parsedUri = runCatching { Uri.parse(trimmed) }.getOrNull()
                                        if (parsedUri != null) {
                                            val streamState = streamViewModel.uiState.value
                                            val matchesPlaylist = streamState.channels.any {
                                                it.streamUrl.trim() == trimmed
                                            }
                                            val queueTitle = if (matchesPlaylist) {
                                                streamState.selectedPlaylist?.name.orEmpty()
                                            } else {
                                                ""
                                            }
                                            val queueItems = if (matchesPlaylist) {
                                                streamState.channels.mapNotNull { channel ->
                                                    val channelUri = runCatching {
                                                        Uri.parse(channel.streamUrl.trim())
                                                    }.getOrNull() ?: return@mapNotNull null
                                                    PlayerQueueItem(
                                                        id = "stream_${channel.id}",
                                                        uri = channelUri,
                                                        title = channel.name,
                                                        subtitle = channel.group,
                                                        isStream = true,
                                                    )
                                                }
                                            } else {
                                                emptyList()
                                            }
                                            PlayerSessionController.setActiveMedia(
                                                uri = parsedUri,
                                                title = title,
                                                isStream = true,
                                                queueTitle = queueTitle,
                                                queueItems = queueItems,
                                            )
                                        }
                                    }
                                },
                            )
                        }

                        DrawerDestination.Settings -> {
                            SettingsScreen(
                                settings = settings,
                                onSelectThemePreset = { preset ->
                                    settingsViewModel.selectThemePreset(preset.id)
                                },
                                onSelectSeekStep = { seconds ->
                                    settingsViewModel.selectSeekStep(seconds)
                                },
                                onSelectDecoderMode = { mode ->
                                    settingsViewModel.selectDecoderMode(mode)
                                },
                                onSelectSubtitleBackgroundColor = { color ->
                                    settingsViewModel.selectSubtitleBackgroundColor(color)
                                },
                                onSetSubtitleBackgroundOpacity = { opacity ->
                                    settingsViewModel.setSubtitleBackgroundOpacity(opacity)
                                },
                                onSetSubtitleAssOverride = { overrideAss ->
                                    settingsViewModel.setSubtitleAssOverride(overrideAss)
                                },
                                onOpenMenu = openDrawer,
                                onReturnToLocal = { currentDestination = DrawerDestination.LocalVideos },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RightDrawerContent(
    currentDestination: DrawerDestination,
    onSelectDestination: (DrawerDestination) -> Unit,
    onClose: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(
                horizontal = spacing.drawerHorizontal,
                vertical = spacing.drawerVertical,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = spacing.xs, bottom = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.drawer_header_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("drawer_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.menu_close_drawer),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(sizes.iconMd),
                )
            }
        }

        HorizontalDivider(
            thickness = sizes.hairline,
            color = colors.outlineSubtle,
        )
        Spacer(modifier = Modifier.height(spacing.md))

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            DrawerMenuItem(
                icon = Icons.Rounded.VideoLibrary,
                label = stringResource(R.string.nav_local_videos),
                selected = currentDestination == DrawerDestination.LocalVideos,
                onClick = { onSelectDestination(DrawerDestination.LocalVideos) },
                testTag = "drawer_item_local_videos",
            )
            DrawerMenuItem(
                icon = Icons.Rounded.LiveTv,
                label = stringResource(R.string.nav_stream_iptv),
                selected = currentDestination == DrawerDestination.StreamIptv,
                onClick = { onSelectDestination(DrawerDestination.StreamIptv) },
                testTag = "drawer_item_stream_iptv",
            )
            DrawerMenuItem(
                icon = Icons.Rounded.Settings,
                label = stringResource(R.string.nav_settings),
                selected = currentDestination == DrawerDestination.Settings,
                onClick = { onSelectDestination(DrawerDestination.Settings) },
                testTag = "drawer_item_settings",
            )
        }
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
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
            .height(sizes.drawerItemHeight)
            .clip(RoundedCornerShape(radii.lg))
            .background(if (selected) colors.primaryMuted else RaihanexOverlayColors.transparent)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.textSecondary,
            modifier = Modifier.size(sizes.iconMd),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .width(sizes.activeIndicatorWidth)
                    .height(sizes.activeIndicatorHeight)
                    .clip(RoundedCornerShape(radii.pill))
                    .background(colors.primary),
            )
        }
    }
}
