package com.example.feature.stream

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.data.SafUriHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException
import java.util.UUID

class StreamViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PlaylistRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(StreamUiState())
    val uiState: StateFlow<StreamUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedPlaylists = repository.playlistsFlow.first()
            val savedSelectedId = repository.selectedPlaylistIdFlow.first()
            val active = savedPlaylists.firstOrNull { it.id == savedSelectedId }
                ?: savedPlaylists.firstOrNull()

            _uiState.update {
                it.copy(
                    playlists = savedPlaylists,
                    selectedPlaylistId = active?.id,
                )
            }

            if (active != null) {
                loadChannelsForPlaylist(active, forceRefresh = false)
            }
        }
    }

    fun selectPlaylist(playlist: PlaylistSource) {
        if (_uiState.value.selectedPlaylistId == playlist.id && _uiState.value.channels.isNotEmpty()) {
            return
        }
        _uiState.update {
            it.copy(
                selectedPlaylistId = playlist.id,
                selectedCategory = null,
                searchQuery = "",
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            repository.setSelectedPlaylistId(playlist.id)
            loadChannelsForPlaylist(playlist, forceRefresh = false)
        }
    }

    fun selectCategory(category: String?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun importRemotePlaylist(
        rawName: String,
        rawUrl: String,
        onSuccess: () -> Unit,
    ) {
        val context = getApplication<Application>()
        val trimmedUrl = M3uParser.normalizeStreamUrl(rawUrl)
        val trimmedName = rawName.trim()

        if (trimmedUrl == null) {
            _uiState.update { it.copy(errorMessage = context.getString(R.string.stream_error_invalid_url)) }
            return
        }

        val resolvedName = trimmedName.ifBlank {
            M3uParser.deriveTitleFromUrl(trimmedUrl, context.getString(R.string.stream_default_playlist_name))
        }
        val playlistId = UUID.randomUUID().toString()
        val defaultGroup = context.getString(R.string.stream_default_channel_group)

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val channels = repository.fetchRemotePlaylist(
                    urlString = trimmedUrl,
                    playlistId = playlistId,
                    defaultGroup = defaultGroup,
                )
                val newSource = PlaylistSource(
                    id = playlistId,
                    name = resolvedName,
                    location = trimmedUrl,
                    type = PlaylistSourceType.REMOTE_URL,
                    channelCount = channels.size,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                )
                val updatedList = listOf(newSource) + _uiState.value.playlists
                repository.savePlaylists(updatedList, newSource.id)

                _uiState.update {
                    it.copy(
                        playlists = updatedList,
                        selectedPlaylistId = newSource.id,
                        channels = channels,
                        selectedCategory = null,
                        searchQuery = "",
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                onSuccess()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = mapErrorMessage(t, isRemote = true),
                    )
                }
            }
        }
    }

    fun importLocalSafPlaylist(uri: Uri) {
        val context = getApplication<Application>()
        SafUriHelper.takePersistableReadPermission(context, uri)

        val playlistId = UUID.randomUUID().toString()
        val defaultGroup = context.getString(R.string.stream_default_channel_group)

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            val resolvedName = SafUriHelper.resolveDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.stream_default_playlist_name)

            try {
                val channels = repository.loadSafPlaylist(
                    uri = uri,
                    playlistId = playlistId,
                    defaultGroup = defaultGroup,
                )
                val newSource = PlaylistSource(
                    id = playlistId,
                    name = resolvedName,
                    location = uri.toString(),
                    type = PlaylistSourceType.LOCAL_SAF,
                    channelCount = channels.size,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                )
                val updatedList = listOf(newSource) + _uiState.value.playlists
                repository.savePlaylists(updatedList, newSource.id)

                _uiState.update {
                    it.copy(
                        playlists = updatedList,
                        selectedPlaylistId = newSource.id,
                        channels = channels,
                        selectedCategory = null,
                        searchQuery = "",
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = mapErrorMessage(t, isRemote = false),
                    )
                }
            }
        }
    }

    fun reloadPlaylist(playlist: PlaylistSource) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedPlaylistId = playlist.id,
                    isLoading = true,
                    errorMessage = null,
                )
            }
            repository.setSelectedPlaylistId(playlist.id)
            loadChannelsForPlaylist(playlist, forceRefresh = true)
        }
    }

    fun reloadActivePlaylist() {
        val active = _uiState.value.selectedPlaylist ?: return
        reloadPlaylist(active)
    }

    fun deletePlaylist(playlist: PlaylistSource) {
        viewModelScope.launch {
            val snapshot = _uiState.value
            val deletingSelected = snapshot.selectedPlaylistId == playlist.id
            val remaining = snapshot.playlists.filterNot { it.id == playlist.id }
            val nextSelected = if (deletingSelected) {
                remaining.firstOrNull()
            } else {
                snapshot.selectedPlaylist
            }

            repository.deleteCache(playlist.id)
            repository.savePlaylists(remaining, nextSelected?.id)

            _uiState.update { current ->
                val stillDeletingSelected = current.selectedPlaylistId == playlist.id
                current.copy(
                    playlists = remaining,
                    selectedPlaylistId = nextSelected?.id,
                    channels = if (stillDeletingSelected) emptyList() else current.channels,
                    selectedCategory = if (stillDeletingSelected) null else current.selectedCategory,
                    errorMessage = null,
                )
            }

            if (deletingSelected && nextSelected != null) {
                loadChannelsForPlaylist(nextSelected, forceRefresh = false)
            }
        }
    }

    private suspend fun loadChannelsForPlaylist(
        playlist: PlaylistSource,
        forceRefresh: Boolean,
    ) {
        val context = getApplication<Application>()
        val defaultGroup = context.getString(R.string.stream_default_channel_group)

        if (!forceRefresh) {
            val cached = repository.readCachedChannels(playlist.id)
            if (!cached.isNullOrEmpty()) {
                _uiState.update {
                    if (it.selectedPlaylistId == playlist.id) {
                        it.copy(channels = cached, isLoading = false, errorMessage = null)
                    } else {
                        it
                    }
                }
                return
            }
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        try {
            val channels = when (playlist.type) {
                PlaylistSourceType.REMOTE_URL -> repository.fetchRemotePlaylist(
                    urlString = playlist.location,
                    playlistId = playlist.id,
                    defaultGroup = defaultGroup,
                )

                PlaylistSourceType.LOCAL_SAF -> repository.loadSafPlaylist(
                    uri = Uri.parse(playlist.location),
                    playlistId = playlist.id,
                    defaultGroup = defaultGroup,
                )
            }

            val updatedList = _uiState.value.playlists.map { source ->
                if (source.id == playlist.id) {
                    source.copy(
                        channelCount = channels.size,
                        lastUpdatedEpochMs = System.currentTimeMillis(),
                    )
                } else {
                    source
                }
            }
            repository.savePlaylists(updatedList, playlist.id)

            _uiState.update {
                if (it.selectedPlaylistId == playlist.id) {
                    it.copy(
                        playlists = updatedList,
                        channels = channels,
                        selectedCategory = it.selectedCategory?.takeIf { cat ->
                            channels.any { ch -> ch.group == cat }
                        },
                        isLoading = false,
                        errorMessage = null,
                    )
                } else {
                    it.copy(playlists = updatedList, isLoading = false)
                }
            }
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = mapErrorMessage(t, isRemote = playlist.type == PlaylistSourceType.REMOTE_URL),
                )
            }
        }
    }

    private fun mapErrorMessage(error: Throwable, isRemote: Boolean): String {
        val context = getApplication<Application>()
        return when (error) {
            is PlaylistTooLargeException -> context.getString(R.string.stream_error_too_large)
            is EmptyPlaylistException -> context.getString(R.string.stream_error_empty_playlist)
            is PlaylistHttpException -> context.getString(R.string.stream_error_http_format, error.statusCode)
            is SocketTimeoutException -> context.getString(R.string.stream_error_timeout)
            else -> if (isRemote) {
                context.getString(R.string.stream_error_network)
            } else {
                context.getString(R.string.stream_error_file_read)
            }
        }
    }
}
