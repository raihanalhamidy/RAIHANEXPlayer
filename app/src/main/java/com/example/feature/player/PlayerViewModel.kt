package com.example.feature.player

import android.app.Application
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import com.example.core.data.DecoderMode
import com.example.core.player.MpvPlayerEngine
import com.example.core.player.PlayerEngine
import com.example.core.player.PlayerState
import kotlinx.coroutines.flow.StateFlow

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val engine: PlayerEngine = MpvPlayerEngine()
    val playerState: StateFlow<PlayerState> = engine.state

    private var currentUri: Uri? = null
    private var currentTitle: String = ""
    private var configuredDecoderMode: DecoderMode = DecoderMode.AUTO_HW

    fun openMedia(uri: Uri, title: String, defaultDecoderMode: DecoderMode) {
        currentUri = uri
        currentTitle = title
        configuredDecoderMode = defaultDecoderMode
        engine.init(getApplication(), defaultDecoderMode)
        engine.setDecoderMode(defaultDecoderMode)
        engine.loadMedia(uri, title)
    }

    fun retry() {
        val uri = currentUri ?: return
        engine.init(getApplication(), configuredDecoderMode)
        engine.loadMedia(uri, currentTitle)
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        engine.init(getApplication(), configuredDecoderMode)
        engine.attachSurface(surface, width, height)
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        engine.onSurfaceChanged(width, height)
    }

    fun detachSurface() {
        engine.detachSurface()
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
        engine.release()
        currentUri = null
        currentTitle = ""
    }

    override fun onCleared() {
        super.onCleared()
        engine.release()
    }
}
