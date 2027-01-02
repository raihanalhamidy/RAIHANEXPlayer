package com.example.feature.player

import android.app.Application
import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleStyleSettings
import com.example.core.player.PlayerEngine
import com.example.core.player.PlayerSessionController
import com.example.core.player.PlayerState
import com.example.core.player.PlayerStatus
import com.example.core.player.VideoScaleMode
import kotlinx.coroutines.flow.StateFlow

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val engine: PlayerEngine = PlayerSessionController.engine
    val playerState: StateFlow<PlayerState> = engine.state

    private var currentUri: Uri? = null
    private var currentTitle: String = ""
    private var currentIsStream: Boolean = false
    private var configuredDecoderMode: DecoderMode = DecoderMode.AUTO_HW
    private var configuredSubtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings()

    /**
     * Loads [uri] only if it is not already loaded/active in the shared engine.
     * Returning from background syncs state instead of reloading from scratch.
     */
    fun openMediaIfNeeded(
        uri: Uri,
        title: String,
        isStream: Boolean,
        defaultDecoderMode: DecoderMode,
        subtitleStyle: SubtitleStyleSettings,
    ) {
        currentUri = uri
        currentTitle = title
        currentIsStream = isStream
        configuredDecoderMode = defaultDecoderMode
        configuredSubtitleStyle = subtitleStyle

        val current = engine.state.value
        val alreadyLoadedSameMedia = current.mediaUri == uri &&
            current.isStream == isStream &&
            current.status != PlayerStatus.Idle &&
            current.status !is PlayerStatus.Error

        if (alreadyLoadedSameMedia) {
            engine.applySubtitleStyle(subtitleStyle)
            engine.syncPlaybackState()
            return
        }

        engine.applySubtitleStyle(subtitleStyle)
        engine.init(getApplication(), defaultDecoderMode)
        engine.setDecoderMode(defaultDecoderMode)
        engine.applySubtitleStyle(subtitleStyle)
        val active = PlayerSessionController.activeMedia.value
        PlayerSessionController.setActiveMedia(
            uri = uri,
            title = title,
            isStream = isStream,
            queueTitle = active?.queueTitle.orEmpty(),
            queueItems = active?.queueItems.orEmpty(),
        )
        engine.loadMedia(uri, title, isStream = isStream)
    }

    fun applySubtitleStyle(style: SubtitleStyleSettings) {
        configuredSubtitleStyle = style
        engine.applySubtitleStyle(style)
    }

    fun syncPlaybackState() {
        engine.syncPlaybackState()
    }

    fun retry() {
        retryWithDecoderMode(configuredDecoderMode)
    }

    fun retryWithDecoderMode(mode: DecoderMode) {
        val active = PlayerSessionController.activeMedia.value
        val uri = currentUri ?: active?.uri ?: return
        val title = currentTitle.ifBlank { active?.title.orEmpty() }
        val isStream = if (currentUri != null) currentIsStream else (active?.isStream == true)
        configuredDecoderMode = mode
        engine.applySubtitleStyle(configuredSubtitleStyle)
        engine.init(getApplication(), mode)
        engine.setDecoderMode(mode)
        engine.applySubtitleStyle(configuredSubtitleStyle)
        PlayerSessionController.setActiveMedia(
            uri = uri,
            title = title,
            isStream = isStream,
            queueTitle = active?.queueTitle.orEmpty(),
            queueItems = active?.queueItems.orEmpty(),
        )
        engine.loadMedia(uri, title, isStream = isStream)
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        engine.applySubtitleStyle(configuredSubtitleStyle)
        engine.init(getApplication(), configuredDecoderMode)
        engine.attachSurface(surface, width, height)
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        engine.onSurfaceChanged(width, height)
    }

    fun detachSurface(surface: Surface? = null) {
        engine.detachSurface(surface)
    }

    fun togglePlayPause() {
        engine.togglePlayPause()
    }

    fun pause() {
        engine.pause()
    }

    fun seekBy(deltaSeconds: Double) {
        engine.seekBy(deltaSeconds)
    }

    fun seekTo(positionSeconds: Double) {
        engine.seekTo(positionSeconds)
    }

    fun toggleDecoderMode() {
        engine.toggleDecoderMode()
    }

    fun setPlaybackSpeed(speed: Double) {
        engine.setPlaybackSpeed(speed)
    }

    fun setVideoScaleMode(mode: VideoScaleMode) {
        engine.setVideoScaleMode(mode)
    }

    fun cycleVideoScaleMode() {
        engine.setVideoScaleMode(engine.state.value.videoScaleMode.next())
    }

    fun refreshTracks() {
        engine.refreshTracks()
    }

    fun selectAudioTrack(trackId: Int) {
        engine.selectAudioTrack(trackId)
    }

    fun selectSubtitleTrack(trackId: Int?) {
        engine.selectSubtitleTrack(trackId)
    }

    fun stopAndRelease() {
        PlayerSessionController.stopAndClearSession()
        currentUri = null
        currentTitle = ""
        currentIsStream = false
    }
}
