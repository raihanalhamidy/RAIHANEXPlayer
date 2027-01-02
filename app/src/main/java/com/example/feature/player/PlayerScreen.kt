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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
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
import com.example.core.player.PlayerStatus
import com.example.core.theme.RaihanexOverlayColors
import com.example.core.theme.RaihanexTheme
import kotlinx.coroutines.delay

private const val HOLD_SPEED_DELAY_MS = 280L
private const val BOOST_SPEED = 2.0
private const val NORMAL_SPEED = 1.0

@Composable
fun PlayerScreen(
    mediaUri: Uri,
    mediaTitle: String,
    isStream: Boolean = false,
    seekStepSeconds: Int,
    defaultDecoderMode: DecoderMode,
    subtitleStyle: SubtitleStyleSettings,
    isInPipMode: Boolean = false,
    viewModel: PlayerViewModel,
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
    var trackSheetVisible by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }
    var isSpeedBoosted by remember { mutableStateOf(false) }

    val enterPipMode: () -> Unit = {
        val activity = context.findActivity()
        val supportsPip = context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_PICTURE_IN_PICTURE,
        )
        if (activity != null && supportsPip) {
            if (isSpeedBoosted) {
                isSpeedBoosted = false
                viewModel.setPlaybackSpeed(NORMAL_SPEED)
            }
            trackSheetVisible = false
            controlsVisible = false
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
            if (!entered) {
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

    val exitPlayer: () -> Unit = {
        if (isSpeedBoosted) {
            isSpeedBoosted = false
            viewModel.setPlaybackSpeed(NORMAL_SPEED)
        }
        viewModel.stopAndRelease()
        onBack()
    }

    BackHandler(enabled = !trackSheetVisible && !isInPipMode, onBack = exitPlayer)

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

    // Lock fullscreen landscape orientation, keep screen awake, and hide system bars
    DisposableEffect(view) {
        val activity = context.findActivity()
        val window = activity?.window
        val previousOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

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
            activity?.requestedOrientation = previousOrientation
        }
    }

    // Sync overlays & system bars on PiP enter/exit without reloading libmpv
    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            trackSheetVisible = false
            controlsVisible = false
            if (isSpeedBoosted) {
                isSpeedBoosted = false
                viewModel.setPlaybackSpeed(NORMAL_SPEED)
            }
        } else {
            controlsVisible = true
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
                    if (isSpeedBoosted) {
                        isSpeedBoosted = false
                        viewModel.setPlaybackSpeed(NORMAL_SPEED)
                    }
                    val currentlyInPip = isInPipMode || (activity?.isInPictureInPictureMode == true)
                    if (!currentlyInPip) {
                        viewModel.pause()
                    }
                }

                Lifecycle.Event.ON_STOP -> {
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
        playerState.isPlaying,
        isScrubbing,
        trackSheetVisible,
        isSpeedBoosted,
        isInPipMode,
        playerState.status,
    ) {
        if (!isInPipMode &&
            controlsVisible &&
            playerState.isPlaying &&
            !isScrubbing &&
            !trackSheetVisible &&
            !isSpeedBoosted &&
            playerState.status is PlayerStatus.Ready
        ) {
            delay(4000L)
            controlsVisible = false
        }
    }

    val displayedProgress = if (isScrubbing) scrubProgress else playerState.progress
    val displayedPosition = if (isScrubbing && playerState.durationSeconds > 0.0) {
        scrubProgress * playerState.durationSeconds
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

        // 2. Tap & Hold-to-Speed (2.0x) gesture layer below buttons/seekbar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(errorState, trackSheetVisible, isInPipMode, playerState.isLiveStream) {
                    if (isInPipMode || errorState != null || trackSheetVisible) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = true,
                            pass = PointerEventPass.Main,
                        )
                        if (down.isConsumed) return@awaitEachGesture

                        val touchSlop = viewConfiguration.touchSlop
                        val isSideZone = !playerState.isLiveStream &&
                            (down.position.x <= size.width * 0.44f ||
                                down.position.x >= size.width * 0.56f)

                        val earlyOutcome = withTimeoutOrNull(HOLD_SPEED_DELAY_MS) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: return@withTimeoutOrNull "cancelled"
                                if (change.isConsumed) return@withTimeoutOrNull "consumed"
                                if (!change.pressed) return@withTimeoutOrNull "tap"
                                if ((change.position - down.position).getDistance() > touchSlop) {
                                    return@withTimeoutOrNull "moved"
                                }
                            }
                        }

                        if (earlyOutcome == null) {
                            if (isSideZone) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isSpeedBoosted = true
                                viewModel.setPlaybackSpeed(BOOST_SPEED)
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (change.isConsumed) break
                                        change.consume()
                                        if (!change.pressed) break
                                    }
                                } finally {
                                    isSpeedBoosted = false
                                    viewModel.setPlaybackSpeed(NORMAL_SPEED)
                                }
                            } else {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: break
                                    if (!change.pressed) break
                                }
                            }
                        } else if (earlyOutcome == "tap") {
                            controlsVisible = !controlsVisible
                        }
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
        if (!isInPipMode && isLoadingMedia && !controlsVisible && !trackSheetVisible) {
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

        // 5. Modular interactive overlay controls (hidden inside PiP mini window)
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible && errorState == null && !trackSheetVisible,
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
                hasActiveSubtitle = playerState.selectedSubtitleTrackId != null,
                seekStepSeconds = seekStepSeconds,
                displayedPositionSeconds = displayedPosition,
                durationSeconds = playerState.durationSeconds,
                displayedProgress = displayedProgress,
                bufferedProgress = playerState.bufferedProgress,
                onBack = exitPlayer,
                onToggleDecoder = {
                    toggleDecoder()
                    controlsVisible = true
                },
                onEnterPip = enterPipMode,
                onOpenTracks = {
                    viewModel.refreshTracks()
                    trackSheetVisible = true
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
                    scrubProgress = fraction
                },
                onScrubFinished = {
                    if (playerState.durationSeconds > 0.0) {
                        viewModel.seekTo(scrubProgress * playerState.durationSeconds)
                    }
                    isScrubbing = false
                },
            )
        }

        // 6. Hold-to-Speed (2.0x) top-center pill indicator
        AnimatedVisibility(
            visible = !isInPipMode && isSpeedBoosted,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = spacing.lg),
        ) {
            SpeedBoostPill()
        }

        // 7. Audio & Subtitle Track Picker Overlay
        TrackPickerOverlay(
            visible = !isInPipMode && trackSheetVisible,
            audioTracks = playerState.audioTracks,
            subtitleTracks = playerState.subtitleTracks,
            selectedAudioTrackId = playerState.selectedAudioTrackId,
            selectedSubtitleTrackId = playerState.selectedSubtitleTrackId,
            onSelectAudioTrack = { id -> viewModel.selectAudioTrack(id) },
            onSelectSubtitleTrack = { id -> viewModel.selectSubtitleTrack(id) },
            onDismiss = { trackSheetVisible = false },
        )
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
