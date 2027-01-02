package com.example.core.player

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerQueueItem(
    val id: String,
    val uri: Uri,
    val title: String,
    val subtitle: String = "",
    val isStream: Boolean = false,
)

data class ActiveMediaSession(
    val uri: Uri,
    val title: String,
    val isStream: Boolean = false,
    val queueTitle: String = "",
    val queueItems: List<PlayerQueueItem> = emptyList(),
)

/**
 * Application-scoped coordinator sharing the active [PlayerEngine] instance between
 * [com.example.feature.player.PlayerViewModel] and [com.example.MainActivity]
 * without leaking Activity or View references.
 */
object PlayerSessionController {
    val engine: PlayerEngine = MpvPlayerEngine()

    private val _activeMedia = MutableStateFlow<ActiveMediaSession?>(null)
    val activeMedia: StateFlow<ActiveMediaSession?> = _activeMedia.asStateFlow()

    fun setActiveMedia(
        uri: Uri,
        title: String,
        isStream: Boolean = false,
        queueTitle: String = "",
        queueItems: List<PlayerQueueItem> = emptyList(),
    ) {
        _activeMedia.value = ActiveMediaSession(
            uri = uri,
            title = title,
            isStream = isStream,
            queueTitle = queueTitle,
            queueItems = queueItems,
        )
    }

    fun stopAndClearSession() {
        _activeMedia.value = null
        engine.release()
    }
}
