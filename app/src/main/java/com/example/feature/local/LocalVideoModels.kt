package com.example.feature.local

import android.net.Uri

data class LocalVideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val displayName: String,
    val folderId: String,
    val folderName: String,
    val durationMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val extension: String,
    val dateModifiedSeconds: Long,
) {
    val resolutionTag: String?
        get() = when {
            width >= 3840 || height >= 2160 -> "4K"
            width >= 1920 || height >= 1080 -> "1080p"
            width >= 1280 || height >= 720 -> "720p"
            width > 0 && height > 0 -> "${height}p"
            else -> null
        }
}

data class VideoFolder(
    val id: String,
    val name: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
)

enum class MediaPermissionState {
    Unknown,
    Granted,
    Denied,
}

data class LocalLibraryUiState(
    val isScanning: Boolean = false,
    val permissionState: MediaPermissionState = MediaPermissionState.Unknown,
    val allVideos: List<LocalVideoItem> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val selectedFolderId: String? = null,
    val isShowingAllVideos: Boolean = false,
    val errorMessage: String? = null,
) {
    val isInVideoList: Boolean
        get() = isShowingAllVideos || selectedFolderId != null

    val selectedFolder: VideoFolder?
        get() = selectedFolderId?.let { id -> folders.firstOrNull { it.id == id } }

    val visibleVideos: List<LocalVideoItem>
        get() = if (selectedFolderId == null) {
            allVideos
        } else {
            allVideos.filter { it.folderId == selectedFolderId }
        }
}
