package com.example.feature.local

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LocalVideosViewModel(application: Application) : AndroidViewModel(application) {

    private val scanner = LocalVideoScanner(application.applicationContext)
    private var scanJob: Job? = null

    private val _uiState = MutableStateFlow(LocalLibraryUiState())
    val uiState: StateFlow<LocalLibraryUiState> = _uiState.asStateFlow()

    init {
        refreshPermissionAndScan()
    }

    fun requiredMediaPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasMediaPermission(): Boolean {
        val ctx = getApplication<Application>()
        return ContextCompat.checkSelfPermission(
            ctx,
            requiredMediaPermission(),
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshPermissionAndScan() {
        val granted = hasMediaPermission()
        _uiState.update {
            it.copy(
                permissionState = if (granted) {
                    MediaPermissionState.Granted
                } else {
                    MediaPermissionState.Denied
                },
            )
        }
        if (granted) {
            scanLocalVideos()
        } else {
            _uiState.update { it.copy(isScanning = false) }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                permissionState = if (granted) {
                    MediaPermissionState.Granted
                } else {
                    MediaPermissionState.Denied
                },
            )
        }
        if (granted) {
            scanLocalVideos()
        }
    }

    fun scanLocalVideos() {
        if (!hasMediaPermission()) {
            _uiState.update {
                it.copy(permissionState = MediaPermissionState.Denied, isScanning = false)
            }
            return
        }

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, errorMessage = null) }
            try {
                val videos = scanner.scanVideos()
                val folders = scanner.groupFolders(videos)
                _uiState.update { current ->
                    val validSelected = current.selectedFolderId?.takeIf { selId ->
                        folders.any { it.id == selId }
                    }
                    current.copy(
                        isScanning = false,
                        allVideos = videos,
                        folders = folders,
                        selectedFolderId = validSelected,
                        errorMessage = null,
                    )
                }
            } catch (t: kotlinx.coroutines.CancellationException) {
                throw t
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = getApplication<Application>()
                            .getString(com.example.R.string.local_scan_error),
                    )
                }
            }
        }
    }

    fun selectFolder(folderId: String?) {
        _uiState.update {
            it.copy(
                selectedFolderId = folderId,
                isShowingAllVideos = false,
            )
        }
    }

    fun openAllVideos() {
        _uiState.update {
            it.copy(
                selectedFolderId = null,
                isShowingAllVideos = true,
            )
        }
    }

    fun returnToFolders() {
        _uiState.update {
            it.copy(
                selectedFolderId = null,
                isShowingAllVideos = false,
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    suspend fun resolveSafTitle(uri: Uri): String = scanner.resolveSafDisplayName(uri)
}
