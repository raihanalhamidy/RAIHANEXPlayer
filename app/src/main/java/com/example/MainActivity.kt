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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.data.AppSettings
import com.example.core.player.PlayerSessionController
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

    val currentPlayback = activeMedia
    if (currentPlayback != null) {
        PlayerScreen(
            mediaUri = currentPlayback.uri,
            mediaTitle = currentPlayback.title,
            isStream = currentPlayback.isStream,
            seekStepSeconds = settings.seekStepSeconds,
            defaultDecoderMode = settings.decoderMode,
            subtitleStyle = settings.subtitleStyle,
            isInPipMode = isInPipMode,
            viewModel = playerViewModel,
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
                        drawerShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                        modifier = Modifier
                            .width(300.dp)
                            .fillMaxHeight(),
                    ) {
                        RightDrawerContent(
                            currentDestination = currentDestination,
                            activeDecoderValue = settings.decoderMode.mpvValue,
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
                                    PlayerSessionController.setActiveMedia(uri, title, isStream = false)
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
                                            PlayerSessionController.setActiveMedia(
                                                uri = parsedUri,
                                                title = title,
                                                isStream = true,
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
    activeDecoderValue: String,
    onSelectDestination: (DrawerDestination) -> Unit,
    onClose: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        // Drawer Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(colors.primary, colors.primary.copy(alpha = 0.7f)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.drawer_header_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.drawer_header_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("drawer_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.menu_close_drawer),
                    tint = colors.textSecondary,
                )
            }
        }

        HorizontalDivider(color = colors.outlineSubtle)
        Spacer(modifier = Modifier.height(16.dp))

        // Navigation Items
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DrawerMenuItem(
                icon = Icons.Rounded.VideoLibrary,
                label = stringResource(R.string.nav_local_videos),
                badge = null,
                selected = currentDestination == DrawerDestination.LocalVideos,
                onClick = { onSelectDestination(DrawerDestination.LocalVideos) },
                testTag = "drawer_item_local_videos",
            )
            DrawerMenuItem(
                icon = Icons.Rounded.LiveTv,
                label = stringResource(R.string.nav_stream_iptv),
                badge = null,
                selected = currentDestination == DrawerDestination.StreamIptv,
                onClick = { onSelectDestination(DrawerDestination.StreamIptv) },
                testTag = "drawer_item_stream_iptv",
            )
            DrawerMenuItem(
                icon = Icons.Rounded.Settings,
                label = stringResource(R.string.nav_settings),
                badge = null,
                selected = currentDestination == DrawerDestination.Settings,
                onClick = { onSelectDestination(DrawerDestination.Settings) },
                testTag = "drawer_item_settings",
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Footer version / engine pill
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.outlineSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "libmpv • arm64-v8a",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} • hwdec=$activeDecoderValue",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    label: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = RaihanexTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primaryMuted else androidx.compose.ui.graphics.Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            if (!badge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceHigh,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
