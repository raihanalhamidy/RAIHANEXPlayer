package com.example.core.player

import android.content.Context
import android.net.Uri
import android.view.Surface
import com.example.core.data.DecoderMode
import kotlinx.coroutines.flow.StateFlow

sealed interface PlayerStatus {
    data object Idle : PlayerStatus
    data object Loading : PlayerStatus
    data object Ready : PlayerStatus
    data object Ended : PlayerStatus
    data class Error(val message: String) : PlayerStatus
}

enum class TrackType {
    AUDIO,
    SUBTITLE,
}

enum class VideoScaleMode(
    val panscan: Double,
    val keepAspect: Boolean,
) {
    FIT(panscan = 0.0, keepAspect = true),
    CROP(panscan = 1.0, keepAspect = true),
    STRETCH(panscan = 0.0, keepAspect = false);

    fun next(): VideoScaleMode = when (this) {
        FIT -> CROP
        CROP -> STRETCH
        STRETCH -> FIT
    }
}

data class MediaTrack(
    val id: Int,
    val type: TrackType,
    val title: String,
    val lang: String,
    val codec: String,
    val selected: Boolean,
    val isDefault: Boolean,
    val isExternal: Boolean,
) {
    val displayLabel: String
        get() = buildString {
            when {
                title.isNotBlank() -> append(title)
                lang.isNotBlank() -> append(lang.uppercase())
                else -> append(if (type == TrackType.AUDIO) "Audio #$id" else "Subtitle #$id")
            }
        }

    val metadataLabel: String
        get() = buildList {
            if (title.isNotBlank() && lang.isNotBlank()) add(lang.uppercase())
            if (codec.isNotBlank()) add(codec.uppercase())
            if (isExternal) add("EXT")
            if (isDefault) add("DEFAULT")
        }.joinToString(" • ")
}

data class PlayerState(
    val status: PlayerStatus = PlayerStatus.Idle,
    val mediaTitle: String = "",
    val mediaUri: Uri? = null,
    val isStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val isBuffering: Boolean = false,
    val positionSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val bufferedSeconds: Double = 0.0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val decoderMode: DecoderMode = DecoderMode.AUTO_HW,
    val activeHwdec: String = DecoderMode.AUTO_HW.mpvValue,
    val playbackSpeed: Double = 1.0,
    val videoScaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val audioTracks: List<MediaTrack> = emptyList(),
    val subtitleTracks: List<MediaTrack> = emptyList(),
    val selectedAudioTrackId: Int? = null,
    val selectedSubtitleTrackId: Int? = null,
) {
    val isLiveStream: Boolean
        get() = isStream && (!durationSeconds.isFinite() || durationSeconds <= 0.0)

    val progress: Float
        get() = if (durationSeconds.isFinite() && durationSeconds > 0.0 && positionSeconds.isFinite()) {
            (positionSeconds / durationSeconds).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        } else {
            0f
        }

    val bufferedProgress: Float
        get() = if (durationSeconds.isFinite() && durationSeconds > 0.0 && bufferedSeconds.isFinite()) {
            (bufferedSeconds / durationSeconds).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        } else {
            0f
        }

    val resolutionLabel: String?
        get() = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}×${videoHeight}" else null
}

/**
 * Clean abstraction over the underlying playback engine (libmpv).
 */
interface PlayerEngine {
    val state: StateFlow<PlayerState>

    fun init(context: Context, defaultDecoderMode: DecoderMode = DecoderMode.AUTO_HW)
    fun attachSurface(surface: Surface, width: Int, height: Int)
    fun onSurfaceChanged(width: Int, height: Int)
    fun detachSurface(surface: Surface? = null)
    fun loadMedia(uri: Uri, title: String, isStream: Boolean = false)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekBy(deltaSeconds: Double)
    fun seekTo(positionSeconds: Double)
    fun setDecoderMode(mode: DecoderMode)
    fun toggleDecoderMode()
    fun setPlaybackSpeed(speed: Double)
    fun setVideoScaleMode(mode: VideoScaleMode)
    fun applySubtitleStyle(style: com.example.core.data.SubtitleStyleSettings)
    fun syncPlaybackState()
    fun refreshTracks()
    fun selectAudioTrack(trackId: Int)
    fun selectSubtitleTrack(trackId: Int?)
    fun release()
}
