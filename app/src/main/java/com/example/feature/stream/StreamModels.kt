package com.example.feature.stream

enum class PlaylistSourceType {
    REMOTE_URL,
    LOCAL_SAF,
}

data class PlaylistSource(
    val id: String,
    val name: String,
    val location: String,
    val type: PlaylistSourceType,
    val channelCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L,
)

data class StreamChannel(
    val id: String,
    val playlistId: String,
    val name: String,
    val group: String,
    val logoUrl: String?,
    val streamUrl: String,
)

data class StreamUiState(
    val playlists: List<PlaylistSource> = emptyList(),
    val selectedPlaylistId: String? = null,
    val channels: List<StreamChannel> = emptyList(),
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val selectedPlaylist: PlaylistSource?
        get() = playlists.firstOrNull { it.id == selectedPlaylistId }

    val categories: List<String>
        get() = channels
            .map { it.group.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase() }

    val filteredChannels: List<StreamChannel>
        get() {
            val query = searchQuery.trim().lowercase()
            return channels.filter { channel ->
                val matchesCategory = selectedCategory == null || channel.group == selectedCategory
                val matchesQuery = query.isEmpty() ||
                    channel.name.lowercase().contains(query) ||
                    channel.group.lowercase().contains(query)
                matchesCategory && matchesQuery
            }
        }
}
