package com.example.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.player.PlayerStatus
import com.example.core.player.formatDurationSeconds
import com.example.core.theme.RaihanexTheme
import com.example.core.theme.TimecodeTextStyle
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    mediaUri: Uri,
    mediaTitle: String,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = RaihanexTheme.colors
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    val exitPlayer: () -> Unit = {
        viewModel.stopAndRelease()
        onBack()
    }

    BackHandler(onBack = exitPlayer)

    // Load selected media when screen opens
    LaunchedEffect(mediaUri) {
        viewModel.openMedia(mediaUri, mediaTitle)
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
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = previousOrientation
        }
    }

    // Pause automatically when app moves to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(controlsVisible, playerState.isPlaying, isScrubbing, playerState.status) {
        if (controlsVisible && playerState.isPlaying && !isScrubbing && playerState.status is PlayerStatus.Ready) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                controlsVisible = !controlsVisible
            }
            .testTag("player_root_surface"),
    ) {
        // libmpv rendering surface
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
                            viewModel.detachSurface()
                        }
                    })
                }
            },
        )

        // Buffering indicator (centered when controls hidden or loading)
        if ((playerState.isBuffering || playerState.status is PlayerStatus.Loading) &&
            playerState.status !is PlayerStatus.Error
        ) {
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
                if (!controlsVisible) {
                    Text(
                        text = stringResource(R.string.player_loading),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                    )
                }
            }
        }

        // Error overlay
        val errorState = playerState.status as? PlayerStatus.Error
        if (errorState != null) {
            PlayerErrorOverlay(
                message = errorState.message,
                onRetry = { viewModel.retry() },
                onBack = exitPlayer,
            )
        }

        // Interactive overlay controls
        AnimatedVisibility(
            visible = controlsVisible && errorState == null,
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
                            0.28f to Color.Black.copy(alpha = 0.25f),
                            0.72f to Color.Black.copy(alpha = 0.25f),
                            1f to Color.Black.copy(alpha = 0.86f),
                        ),
                    )
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                // Top Bar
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

                    playerState.resolutionLabel?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.surfaceHigh.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = res,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.primaryMuted.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = "hwdec=${playerState.activeHwdec}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Center Playback Controls (-10s, Play/Pause, +10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    // Rewind -10s
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable {
                                viewModel.seekBy(-10.0)
                                controlsVisible = true
                            }
                            .testTag("player_rewind_10_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.action_rewind_10),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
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

                    // Forward +10s
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable {
                                viewModel.seekBy(10.0)
                                controlsVisible = true
                            }
                            .testTag("player_forward_10_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.action_forward_10),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }

                // Bottom Thin Seekbar (4.dp track, small round thumb, >=48.dp touch target)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp),
                ) {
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

    Box(
        modifier = modifier
            .height(48.dp)
            .semantics {
                contentDescription = seekbarLabel
                progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
                setProgress { targetValue ->
                    if (!enabled) {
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
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onValueChange(fraction)
                    onValueChangeFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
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
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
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
            val clampedBuffered = bufferedProgress.coerceIn(0f, 1f)
            if (clampedBuffered > 0f) {
                drawRoundRect(
                    color = bufferedTrackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(widthPx * clampedBuffered, trackHeightPx),
                    cornerRadius = corner,
                )
            }

            // Active played track
            val clampedProgress = progress.coerceIn(0f, 1f)
            val activeWidth = widthPx * clampedProgress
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
                x = activeWidth.coerceIn(thumbRadius.toPx(), (widthPx - thumbRadius.toPx()).coerceAtLeast(thumbRadius.toPx())),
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
            modifier = Modifier.width(420.dp),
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
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_back_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_back),
                            color = colors.textPrimary,
                        )
                    }
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_retry_button"),
                    ) {
                        Text(text = stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
