package com.example.core.player

import android.content.Context
import android.net.Uri
import android.view.Surface
import kotlinx.coroutines.flow.StateFlow

sealed interface PlayerStatus {
    data object Idle : PlayerStatus
    data object Loading : PlayerStatus
    data object Ready : PlayerStatus
    data object Ended : PlayerStatus
    data class Error(val message: String) : PlayerStatus
}

data class PlayerState(
    val status: PlayerStatus = PlayerStatus.Idle,
    val mediaTitle: String = "",
    val mediaUri: Uri? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val bufferedSeconds: Double = 0.0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val activeHwdec: String = "auto-safe",
) {
    val progress: Float
        get() = if (durationSeconds > 0.0) {
            (positionSeconds / durationSeconds).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

    val bufferedProgress: Float
        get() = if (durationSeconds > 0.0) {
            (bufferedSeconds / durationSeconds).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

    val resolutionLabel: String?
        get() = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}×${videoHeight}" else null
}

/**
 * Clean abstraction over the underlying playback engine (libmpv in stage 1).
 */
interface PlayerEngine {
    val state: StateFlow<PlayerState>

    fun init(context: Context)
    fun attachSurface(surface: Surface, width: Int, height: Int)
    fun onSurfaceChanged(width: Int, height: Int)
    fun detachSurface()
    fun loadMedia(uri: Uri, title: String)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekBy(deltaSeconds: Double)
    fun seekTo(positionSeconds: Double)
    fun release()
}
