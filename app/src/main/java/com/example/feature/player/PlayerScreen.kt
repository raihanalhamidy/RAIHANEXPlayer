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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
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
import com.example.core.player.formatDurationSeconds
import com.example.core.theme.JetBrainsMonoFamily
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.TimecodeTextStyle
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player_root_surface"),
    ) {
        // 1. libmpv rendering surface
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            val rect = holder.surfaceFrame
                            viewModel.attachSurface(
                                holder.surface,
                                rect.width().coerceAtLeast(width),
                                rect.height().coerceAtLeast(height),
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

        // 2. Tap & Hold-to-Speed (2.0x) gesture layer below buttons/seekbar.
        // Uses requireUnconsumed = true and checks change.isConsumed so it never conflicts
        // with the seekbar or control buttons.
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
                            // Finger remained down unconsumed for >= 280ms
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
                                // Drain pointer release cleanly without toggling speed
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
        val isLoadingMedia = (playerState.isLoading || playerState.status is PlayerStatus.Loading) &&
            errorState == null
        if (!isInPipMode && (isLoadingMedia || playerState.isBuffering) && errorState == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(40.dp),
                )
                if (!controlsVisible || isLoadingMedia) {
                    Text(
                        text = stringResource(R.string.player_loading),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                    )
                }
            }
        }

        // 3b. Persistent Back & HW+/SW switch while loading even if overlay controls are hidden
        if (!isInPipMode && isLoadingMedia && !controlsVisible && !trackSheetVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = exitPlayer,
                    modifier = Modifier.testTag("player_loading_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable {
                            val nextMode = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                DecoderMode.SOFTWARE
                            } else {
                                DecoderMode.AUTO_HW
                            }
                            viewModel.retryWithDecoderMode(nextMode)
                        }
                        .testTag("player_loading_decoder_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                            colors.primaryMuted.copy(alpha = 0.92f)
                        } else {
                            colors.surfaceHigh.copy(alpha = 0.92f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                colors.primary.copy(alpha = 0.7f)
                            } else {
                                colors.warning.copy(alpha = 0.8f)
                            },
                        ),
                    ) {
                        Text(
                            text = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                stringResource(R.string.player_retry_sw_mode)
                            } else {
                                playerState.decoderMode.shortBadge
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                colors.textPrimary
                            } else {
                                colors.warning
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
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

        // 5. Interactive overlay controls (hidden inside PiP mini window)
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible && errorState == null && !trackSheetVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.78f),
                            0.28f to Color.Black.copy(alpha = 0.22f),
                            0.72f to Color.Black.copy(alpha = 0.22f),
                            1f to Color.Black.copy(alpha = 0.86f),
                        ),
                    )
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                // Top Bar: Back, Title, Resolution, Quick HW/SW Toggle, Audio/Subtitle Picker
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = exitPlayer,
                        modifier = Modifier.testTag("player_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Text(
                        text = playerState.mediaTitle.ifBlank { mediaTitle },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    if (playerState.isLiveStream) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.primaryMuted.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.testTag("player_live_badge"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary),
                                )
                                Text(
                                    text = stringResource(R.string.player_live_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }

                    playerState.resolutionLabel?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.surfaceHigh.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = res,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // Quick HW / SW Decoder Toggle pill (>= 48.dp touch target)
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable {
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
                                controlsVisible = true
                            }
                            .testTag("player_decoder_toggle_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                colors.primaryMuted.copy(alpha = 0.92f)
                            } else {
                                colors.surfaceHigh.copy(alpha = 0.92f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                    colors.primary.copy(alpha = 0.7f)
                                } else {
                                    colors.warning.copy(alpha = 0.8f)
                                },
                            ),
                        ) {
                            Text(
                                text = playerState.decoderMode.shortBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (playerState.decoderMode == DecoderMode.AUTO_HW) {
                                    colors.textPrimary
                                } else {
                                    colors.warning
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    // Picture-in-Picture (Layar Mini) button (>= 48.dp touch target)
                    IconButton(
                        onClick = enterPipMode,
                        modifier = Modifier.testTag("player_pip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.player_pip_cd),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Audio & Subtitle track picker button (>= 48.dp touch target)
                    IconButton(
                        onClick = {
                            viewModel.refreshTracks()
                            trackSheetVisible = true
                        },
                        modifier = Modifier.testTag("player_tracks_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = stringResource(R.string.player_tracks_button),
                            tint = if (playerState.selectedSubtitleTrackId != null) {
                                colors.primary
                            } else {
                                colors.textPrimary
                            },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Center Playback Controls (-Xs, Play/Pause, +Xs) — hide seek buttons for LIVE streams
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    if (!playerState.isLiveStream) {
                        DynamicSeekButton(
                            isForward = false,
                            seconds = seekStepSeconds,
                            onClick = {
                                viewModel.seekBy(-seekStepSeconds.toDouble())
                                controlsVisible = true
                            },
                            testTag = "player_rewind_button",
                        )
                    }

                    // Primary Play / Pause / Replay button
                    Surface(
                        shape = CircleShape,
                        color = colors.primary,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable {
                                viewModel.togglePlayPause()
                                controlsVisible = true
                            }
                            .testTag("player_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val icon = when {
                                playerState.status is PlayerStatus.Ended -> Icons.Rounded.Replay
                                playerState.isPlaying -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            }
                            val cd = when {
                                playerState.isPlaying -> stringResource(R.string.action_pause)
                                else -> stringResource(R.string.action_play)
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = cd,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }

                    if (!playerState.isLiveStream) {
                        DynamicSeekButton(
                            isForward = true,
                            seconds = seekStepSeconds,
                            onClick = {
                                viewModel.seekBy(seekStepSeconds.toDouble())
                                controlsVisible = true
                            },
                            testTag = "player_forward_button",
                        )
                    }
                }

                // Bottom bar: live status line for LIVE streams, thin seekbar for VOD/local media
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp),
                ) {
                    if (playerState.isLiveStream) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("player_live_status_bar"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary),
                            )
                            Text(
                                text = if (playerState.isBuffering || playerState.status is PlayerStatus.Loading) {
                                    stringResource(R.string.player_live_buffering)
                                } else {
                                    stringResource(R.string.player_live_status)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (playerState.positionSeconds > 0.0) {
                                Text(
                                    text = formatDurationSeconds(playerState.positionSeconds),
                                    style = TimecodeTextStyle,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = formatDurationSeconds(displayedPosition),
                                style = TimecodeTextStyle,
                                color = colors.textPrimary,
                            )

                            ThinVideoSeekbar(
                                progress = displayedProgress,
                                bufferedProgress = playerState.bufferedProgress,
                                enabled = playerState.durationSeconds > 0.0,
                                activeTrackColor = colors.primary,
                                bufferedTrackColor = Color.White.copy(alpha = 0.35f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                thumbColor = colors.onPrimary,
                                onValueChange = { fraction ->
                                    isScrubbing = true
                                    scrubProgress = fraction
                                },
                                onValueChangeFinished = {
                                    if (playerState.durationSeconds > 0.0) {
                                        viewModel.seekTo(scrubProgress * playerState.durationSeconds)
                                    }
                                    isScrubbing = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_seekbar"),
                            )

                            Text(
                                text = formatDurationSeconds(playerState.durationSeconds),
                                style = TimecodeTextStyle,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        // 6. Hold-to-Speed (2.0x) top-center pill indicator
        AnimatedVisibility(
            visible = !isInPipMode && isSpeedBoosted,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = 18.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.85f)),
                modifier = Modifier.testTag("player_speed_2x_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.player_speed_2x_badge),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.textPrimary,
                    )
                }
            }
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

@Composable
private fun DynamicSeekButton(
    isForward: Boolean,
    seconds: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = RaihanexTheme.colors
    val label = if (isForward) "+${seconds}s" else "-${seconds}s"
    val contentDesc = if (isForward) {
        stringResource(R.string.player_forward_dynamic_cd, seconds)
    } else {
        stringResource(R.string.player_rewind_dynamic_cd, seconds)
    }

    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.56f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = Modifier
            .size(60.dp)
            .clip(CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Custom thin seekbar:
 * - Track height: 4.dp
 * - Small round thumb: 12.dp idle / 16.dp while dragging
 * - Minimum interactive touch height: 48.dp
 */
@Composable
private fun ThinVideoSeekbar(
    progress: Float,
    bufferedProgress: Float,
    enabled: Boolean,
    activeTrackColor: Color,
    bufferedTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) 8.dp else 6.dp,
        animationSpec = spring(),
        label = "seekbar_thumb_radius",
    )
    val seekbarLabel = stringResource(R.string.player_seekbar_label)

    val safeProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val safeBuffered = if (bufferedProgress.isFinite()) bufferedProgress.coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .height(48.dp)
            .semantics {
                contentDescription = seekbarLabel
                progressBarRangeInfo = ProgressBarRangeInfo(safeProgress, 0f..1f)
                setProgress { targetValue ->
                    if (!enabled || !targetValue.isFinite()) {
                        false
                    } else {
                        onValueChange(targetValue.coerceIn(0f, 1f))
                        onValueChangeFinished()
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    if (size.width <= 0) return@detectTapGestures
                    val fraction = (offset.x / size.width.toFloat())
                        .takeIf { it.isFinite() }
                        ?.coerceIn(0f, 1f)
                        ?: 0f
                    onValueChange(fraction)
                    onValueChangeFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (size.width <= 0) return@detectHorizontalDragGestures
                        dragging = true
                        val fraction = (offset.x / size.width.toFloat())
                            .takeIf { it.isFinite() }
                            ?.coerceIn(0f, 1f)
                            ?: 0f
                        onValueChange(fraction)
                    },
                    onDragEnd = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (size.width <= 0) return@detectHorizontalDragGestures
                        val fraction = (change.position.x / size.width.toFloat())
                            .takeIf { it.isFinite() }
                            ?.coerceIn(0f, 1f)
                            ?: 0f
                        onValueChange(fraction)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
        ) {
            val trackHeightPx = 4.dp.toPx()
            val trackTop = (size.height - trackHeightPx) / 2f
            val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
            val widthPx = size.width

            // Inactive background track
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, trackTop),
                size = Size(widthPx, trackHeightPx),
                cornerRadius = corner,
            )

            // Buffered track
            if (safeBuffered > 0f) {
                drawRoundRect(
                    color = bufferedTrackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(widthPx * safeBuffered, trackHeightPx),
                    cornerRadius = corner,
                )
            }

            // Active played track
            val activeWidth = widthPx * safeProgress
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(activeWidth, trackHeightPx),
                    cornerRadius = corner,
                )
            }

            // Small round thumb with subtle crimson ring
            val thumbCenter = Offset(
                x = activeWidth.coerceIn(
                    thumbRadius.toPx(),
                    (widthPx - thumbRadius.toPx()).coerceAtLeast(thumbRadius.toPx()),
                ),
                y = size.height / 2f,
            )
            if (dragging) {
                drawCircle(
                    color = activeTrackColor.copy(alpha = 0.35f),
                    radius = (thumbRadius + 5.dp).toPx(),
                    center = thumbCenter,
                )
            }
            drawCircle(
                color = activeTrackColor,
                radius = thumbRadius.toPx(),
                center = thumbCenter,
            )
            drawCircle(
                color = thumbColor,
                radius = (thumbRadius - 2.dp).coerceAtLeast(3.dp).toPx(),
                center = thumbCenter,
            )
        }
    }
}

@Composable
private fun PlayerErrorOverlay(
    message: String,
    showSwitchToSw: Boolean,
    onSwitchToSw: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = RaihanexTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = 0.94f))
            .displayCutoutPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = stringResource(R.string.player_error_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message.ifBlank { stringResource(R.string.player_error_default) },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outline),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_back_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_back),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                    if (showSwitchToSw) {
                        OutlinedButton(
                            onClick = onSwitchToSw,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.85f)),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("player_error_sw_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.player_retry_sw_mode),
                                color = colors.warning,
                                maxLines = 1,
                            )
                        }
                    }
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_retry_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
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
