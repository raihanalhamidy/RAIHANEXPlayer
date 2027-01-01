package com.example.core.player

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveMediaSession(
    val uri: Uri,
    val title: String,
    val isStream: Boolean = false,
)

/**
 * Application-scoped coordinator sharing the active [PlayerEngine] instance between
 * [com.example.feature.player.PlayerViewModel], [com.example.MainActivity], and
 * [BackgroundPlaybackService] without leaking Activity or View references.
 */
object PlayerSessionController {
    val engine: PlayerEngine = MpvPlayerEngine()

    private val _activeMedia = MutableStateFlow<ActiveMediaSession?>(null)
    val activeMedia: StateFlow<ActiveMediaSession?> = _activeMedia.asStateFlow()

    private val _backgroundPlayEnabled = MutableStateFlow(false)
    val backgroundPlayEnabled: StateFlow<Boolean> = _backgroundPlayEnabled.asStateFlow()

    fun setActiveMedia(uri: Uri, title: String, isStream: Boolean = false) {
        _activeMedia.value = ActiveMediaSession(uri = uri, title = title, isStream = isStream)
    }

    fun setBackgroundPlayEnabled(enabled: Boolean) {
        _backgroundPlayEnabled.value = enabled
    }

    fun stopAndClearSession() {
        _backgroundPlayEnabled.value = false
        _activeMedia.value = null
        engine.release()
    }
}
