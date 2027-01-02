package com.example.feature.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Rational
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleStyleSettings
import com.example.core.player.PlayerQueueItem
import com.example.core.player.PlayerStatus
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val NORMAL_SPEED = 1.0
private const val BOOST_SPEED = 2.0
private const val CONTROLS_AUTO_HIDE_MS = 4000L
private const val UNLOCK_BUTTON_AUTO_HIDE_MS = 3000L
private const val DOUBLE_TAP_FEEDBACK_MS = 550L
private val PLAYBACK_SPEED_STEPS = listOf(0.75, 1.0, 1.25, 1.5, 2.0)

@Composable
fun PlayerScreen(
    mediaUri: Uri,
    mediaTitle: String,
    isStream: Boolean = false,
    queueTitle: String = "",
    queueItems: List<PlayerQueueItem> = emptyList(),
    seekStepSeconds: Int,
    defaultDecoderMode: DecoderMode,
    subtitleStyle: SubtitleStyleSettings,
    isInPipMode: Boolean = false,
    viewModel: PlayerViewModel,
    onSelectQueueItem: (PlayerQueueItem) -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var trackSheetVisible by remember { mutableStateOf(false) }
    var playlistSheetVisible by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    var isSpeedBoosted by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableDoubleStateOf(NORMAL_SPEED) }

    var doubleTapFeedbackVisible by remember { mutableStateOf(false) }
    var doubleTapFeedbackPlaying by remember { mutableStateOf(true) }
    var doubleTapFeedbackToken by remember { mutableIntStateOf(0) }

    val latestPlayerState by rememberUpdatedState(playerState)
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestIsLocked by rememberUpdatedState(isLocked)

    val restoreSpeedIfBoosted: () -> Unit = {
        if (isSpeedBoosted) {
            isSpeedBoosted = false
            viewModel.setPlaybackSpeed(speedBeforeBoost)
        }
    }

    val enterPipMode: () -> Unit = {
        val activity = context.findActivity()
        val supportsPip = context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_PICTURE_IN_PICTURE,
        )
        if (activity != null && supportsPip) {
            restoreSpeedIfBoosted()
            moreMenuExpanded = false
            trackSheetVisible = false
            playlistSheetVisible = false
            controlsVisible = false
            unlockButtonVisible = false
            val aspectRatio = computeSafePipAspectRatio(
                width = playerState.videoWidth,
                height = playerState.videoHeight,
            )
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(aspectRatio)
                .build()
            val entered = try {
                activity.enterPictureInPictureMode(params)
            } catch (_: IllegalStateException) {
                false
            }
            if (!entered && !isLocked) {
                controlsVisible = true
            }
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.player_pip_unsupported),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val toggleOrientation: () -> Unit = {
        val activity = context.findActivity()
        val nextLandscape = !isLandscape
        isLandscape = nextLandscape
        activity?.requestedOrientation = if (nextLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        controlsVisible = true
    }

    val exitPlayer: () -> Unit = {
        viewModel.stopAndRelease()
        onBack()
    }

    val anySheetOpen = trackSheetVisible || playlistSheetVisible
    BackHandler(enabled = !anySheetOpen && !isInPipMode) {
        if (isLocked) {
            unlockButtonVisible = true
        } else {
            exitPlayer()
        }
    }

    // Load selected media only if not already loaded in the shared session engine
    LaunchedEffect(mediaUri, isStream) {
        viewModel.openMediaIfNeeded(
            uri = mediaUri,
            title = mediaTitle,
            isStream = isStream,
            defaultDecoderMode = defaultDecoderMode,
            subtitleStyle = subtitleStyle,
        )
    }

    // Apply subtitle styling live when changed in Settings
    LaunchedEffect(subtitleStyle) {
        viewModel.applySubtitleStyle(subtitleStyle)
    }

    // Set fullscreen landscape orientation on enter, keep screen awake, hide system bars,
    // and restore SCREEN_ORIENTATION_UNSPECIFIED when exiting the player.
    DisposableEffect(view) {
        val activity = context.findActivity()
        val window = activity?.window

        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            viewModel.setPlaybackSpeed(NORMAL_SPEED)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Sync overlays & system bars on PiP enter/exit without reloading libmpv
    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            restoreSpeedIfBoosted()
            moreMenuExpanded = false
            trackSheetVisible = false
            playlistSheetVisible = false
            controlsVisible = false
            unlockButtonVisible = false
            doubleTapFeedbackVisible = false
        } else {
            if (isLocked) {
                unlockButtonVisible = true
            } else {
                controlsVisible = true
            }
            val window = context.findActivity()?.window
            window?.let {
                val controller = WindowCompat.getInsetsController(it, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Lifecycle sync:
    // - ON_PAUSE: keep playing ONLY while inside Picture-in-Picture mode.
    // - ON_STOP: always pause cleanly (lockscreen, leaving app, or PiP window closed/swiped away).
    // - ON_RESUME: sync Play/Pause and position from libmpv without reloading.
    DisposableEffect(lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            val activity = context.findActivity()
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    restoreSpeedIfBoosted()
                    val currentlyInPip = isInPipMode || (activity?.isInPictureInPictureMode == true)
                    if (!currentlyInPip) {
                        viewModel.pause()
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    restoreSpeedIfBoosted()
                    viewModel.pause()
                }

                Lifecycle.Event.ON_RESUME -> {
                    viewModel.syncPlaybackState()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(
        controlsVisible,
        isLocked,
        playerState.isPlaying,
        isScrubbing,
        isSpeedBoosted,
        moreMenuExpanded,
        trackSheetVisible,
        playlistSheetVisible,
        isInPipMode,
        playerState.status,
    ) {
        if (!isInPipMode &&
            !isLocked &&
            controlsVisible &&
            playerState.isPlaying &&
            !isScrubbing &&
            !isSpeedBoosted &&
            !moreMenuExpanded &&
            !trackSheetVisible &&
            !playlistSheetVisible &&
            playerState.status is PlayerStatus.Ready
        ) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    // Safety reset if lock mode or live stream starts while holding 2.0x
    LaunchedEffect(isLocked, playerState.isLiveStream) {
        if (isLocked || playerState.isLiveStream) {
            restoreSpeedIfBoosted()
        }
    }

    // Never show double-tap feedback icon alongside visible controls
    LaunchedEffect(controlsVisible, isLocked) {
        if (controlsVisible || isLocked) {
            doubleTapFeedbackVisible = false
        }
    }

    // Auto-hide temporary unlock button while locked
    LaunchedEffect(isLocked, unlockButtonVisible) {
        if (isLocked && unlockButtonVisible) {
            delay(UNLOCK_BUTTON_AUTO_HIDE_MS)
            unlockButtonVisible = false
        }
    }

    // Auto-dismiss brief double-tap play/pause feedback badge
    LaunchedEffect(doubleTapFeedbackToken) {
        if (doubleTapFeedbackToken > 0 && !latestControlsVisible && !latestIsLocked) {
            doubleTapFeedbackVisible = true
            delay(DOUBLE_TAP_FEEDBACK_MS)
            doubleTapFeedbackVisible = false
        }
    }

    val safeDurationSeconds = if (playerState.durationSeconds.isFinite()) {
        playerState.durationSeconds.coerceAtLeast(0.0)
    } else {
        0.0
    }
    val displayedProgress = if (isScrubbing) scrubProgress else playerState.progress
    val displayedPosition = if (isScrubbing && safeDurationSeconds > 0.0) {
        scrubProgress * safeDurationSeconds
    } else {
        playerState.positionSeconds
    }
    val errorState = playerState.status as? PlayerStatus.Error
    val isLoadingMedia = (playerState.isLoading || playerState.status is PlayerStatus.Loading) &&
        errorState == null

    val toggleDecoder: () -> Unit = {
        if (isLoadingMedia) {
            val nextMode = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                DecoderMode.SOFTWARE
            } else {
                DecoderMode.AUTO_HW
            }
            viewModel.retryWithDecoderMode(nextMode)
        } else {
            viewModel.toggleDecoderMode()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RaihanexOverlayColors.black)
            .testTag("player_root_surface"),
    ) {
        // 1. libmpv rendering surface (untouched core flow)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            val rect = holder.surfaceFrame
                            viewModel.attachSurface(
                                holder.surface,
                                rect.width(),
                                rect.height(),
                            )
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int,
                        ) {
                            viewModel.onSurfaceChanged(width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            viewModel.detachSurface(holder.surface)
                        }
                    })
                }
            },
        )

        // 2. Unified gesture layer: 1x tap (toggle controls/unlock), 2x tap (Play/Pause), Hold (2.0x speed)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(errorState, anySheetOpen, isInPipMode, isLocked) {
                    if (isInPipMode || errorState != null || anySheetOpen) return@pointerInput
                    if (isLocked) {
                        detectTapGestures(
                            onTap = {
                                unlockButtonVisible = !unlockButtonVisible
                            },
                        )
                    } else {
                        detectTapGestures(
                            onTap = {
                                moreMenuExpanded = false
                                controlsVisible = !controlsVisible
                            },
                            onDoubleTap = {
                                val nextPlaying = !latestPlayerState.isPlaying
                                val shouldFlashFeedback = !latestControlsVisible
                                viewModel.togglePlayPause()
                                if (shouldFlashFeedback) {
                                    doubleTapFeedbackPlaying = nextPlaying
                                    doubleTapFeedbackToken++
                                } else {
                                    doubleTapFeedbackVisible = false
                                }
                            },
                            onLongPress = {
                                if (!latestPlayerState.isLiveStream && !latestIsLocked && !isSpeedBoosted) {
                                    speedBeforeBoost = latestPlayerState.playbackSpeed
                                    isSpeedBoosted = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setPlaybackSpeed(BOOST_SPEED)
                                }
                            },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    restoreSpeedIfBoosted()
                                }
                            },
                        )
                    }
                },
        )

        // 3. Buffering / loading indicator (hidden inside PiP mini window)
        if (!isInPipMode && (isLoadingMedia || playerState.isBuffering) && errorState == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = sizes.playerLoadingStroke,
                    modifier = Modifier.size(sizes.playerLoadingSpinner),
                )
                if (!controlsVisible || isLoadingMedia) {
                    Text(
                        text = stringResource(R.string.player_loading),
                        style = MaterialTheme.typography.labelMedium,
                        color = RaihanexOverlayColors.textPrimary,
                    )
                }
            }
        }

        // 3b. Persistent Back & HW+/SW switch while loading even if overlay controls are hidden
        if (!isInPipMode && !isLocked && isLoadingMedia && !controlsVisible && !anySheetOpen) {
            PlayerLoadingTopBar(
                decoderMode = playerState.decoderMode,
                onBack = exitPlayer,
                onToggleDecoder = toggleDecoder,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // 4. Error overlay (hidden inside PiP mini window)
        if (!isInPipMode && errorState != null) {
            PlayerErrorOverlay(
                message = errorState.message,
                showSwitchToSw = playerState.decoderMode == DecoderMode.AUTO_HW,
                onSwitchToSw = { viewModel.retryWithDecoderMode(DecoderMode.SOFTWARE) },
                onRetry = { viewModel.retry() },
                onBack = exitPlayer,
            )
        }

        // 5. Modular interactive overlay controls (hidden when locked or in PiP)
        AnimatedVisibility(
            visible = !isInPipMode && !isLocked && controlsVisible && errorState == null && !anySheetOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            PlayerControlsOverlay(
                title = playerState.mediaTitle.ifBlank { mediaTitle },
                isLiveStream = playerState.isLiveStream,
                isPlaying = playerState.isPlaying,
                isEnded = playerState.status is PlayerStatus.Ended,
                isBuffering = playerState.isBuffering,
                isLoading = playerState.status is PlayerStatus.Loading,
                decoderMode = playerState.decoderMode,
                playbackSpeed = playerState.playbackSpeed,
                videoScaleMode = playerState.videoScaleMode,
                hasActiveSubtitle = playerState.selectedSubtitleTrackId != null,
                moreMenuExpanded = moreMenuExpanded,
                seekStepSeconds = seekStepSeconds,
                displayedPositionSeconds = displayedPosition,
                durationSeconds = safeDurationSeconds,
                displayedProgress = displayedProgress,
                bufferedProgress = playerState.bufferedProgress,
                onBack = exitPlayer,
                onEnterPip = enterPipMode,
                onToggleOrientation = toggleOrientation,
                onLockScreen = {
                    moreMenuExpanded = false
                    controlsVisible = false
                    isLocked = true
                    unlockButtonVisible = true
                },
                onMoreMenuExpandedChange = { moreMenuExpanded = it },
                onToggleDecoder = {
                    toggleDecoder()
                    controlsVisible = true
                },
                onCycleScaleMode = {
                    viewModel.cycleVideoScaleMode()
                    controlsVisible = true
                },
                onCyclePlaybackSpeed = {
                    viewModel.setPlaybackSpeed(nextPlaybackSpeed(playerState.playbackSpeed))
                    controlsVisible = true
                },
                onOpenTracks = {
                    moreMenuExpanded = false
                    viewModel.refreshTracks()
                    trackSheetVisible = true
                },
                onOpenPlaylist = {
                    moreMenuExpanded = false
                    playlistSheetVisible = true
                },
                onSeekBy = { delta ->
                    viewModel.seekBy(delta)
                    controlsVisible = true
                },
                onTogglePlayPause = {
                    viewModel.togglePlayPause()
                    controlsVisible = true
                },
                onScrubChange = { fraction ->
                    isScrubbing = true
                    scrubProgress = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
                },
                onScrubFinished = {
                    if (safeDurationSeconds > 0.0) {
                        viewModel.seekTo(scrubProgress * safeDurationSeconds)
                    }
                    isScrubbing = false
                },
            )
        }

        // 6. Single small unlock button shown when screen lock is active
        AnimatedVisibility(
            visible = !isInPipMode && isLocked && unlockButtonVisible && errorState == null,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            PlayerUnlockButton(
                onUnlock = {
                    isLocked = false
                    unlockButtonVisible = false
                    controlsVisible = true
                },
            )
        }

        // 7. Compact top-center '2x' indicator while holding screen
        AnimatedVisibility(
            visible = !isInPipMode && !isLocked && isSpeedBoosted && errorState == null,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = spacing.lg),
        ) {
            SpeedBoostPill()
        }

        // 7b. Single brief center Play/Pause icon ONLY when controls are hidden
        AnimatedVisibility(
            visible = !isInPipMode &&
                !isLocked &&
                !controlsVisible &&
                !anySheetOpen &&
                doubleTapFeedbackVisible &&
                errorState == null,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.88f),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            DoubleTapFeedbackBadge(isPlaying = doubleTapFeedbackPlaying)
        }

        // 8. Audio & Subtitle Track Picker Overlay
        TrackPickerOverlay(
            visible = !isInPipMode && !isLocked && trackSheetVisible,
            audioTracks = playerState.audioTracks,
            subtitleTracks = playerState.subtitleTracks,
            selectedAudioTrackId = playerState.selectedAudioTrackId,
            selectedSubtitleTrackId = playerState.selectedSubtitleTrackId,
            onSelectAudioTrack = { id -> viewModel.selectAudioTrack(id) },
            onSelectSubtitleTrack = { id -> viewModel.selectSubtitleTrack(id) },
            onDismiss = { trackSheetVisible = false },
        )

        // 9. Folder / IPTV Playlist Picker Overlay
        PlaylistPickerOverlay(
            visible = !isInPipMode && !isLocked && playlistSheetVisible,
            queueTitle = queueTitle,
            isStream = isStream,
            items = queueItems,
            currentMediaUri = mediaUri,
            onSelectItem = { item ->
                onSelectQueueItem(item)
                playlistSheetVisible = false
            },
            onDismiss = { playlistSheetVisible = false },
        )
    }
}

private fun nextPlaybackSpeed(current: Double): Double {
    val currentIndex = PLAYBACK_SPEED_STEPS.indexOfFirst { abs(it - current) < 0.05 }
    return if (currentIndex == -1) {
        NORMAL_SPEED
    } else {
        PLAYBACK_SPEED_STEPS[(currentIndex + 1) % PLAYBACK_SPEED_STEPS.size]
    }
}

private fun computeSafePipAspectRatio(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    val raw = width.toFloat() / height.toFloat()
    if (!raw.isFinite() || raw <= 0f) return Rational(16, 9)
    return when {
        raw < 0.418f -> Rational(418, 1000)
        raw > 2.39f -> Rational(239, 100)
        else -> Rational((raw * 1000f).toInt().coerceIn(418, 2390), 1000)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
