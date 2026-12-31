package com.example.feature.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device video folders via MediaStore and resolves display metadata
 * for files chosen through the Storage Access Framework (SAF).
 */
class LocalVideoScanner(private val context: Context) {

    suspend fun scanVideos(): List<LocalVideoItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalVideoItem>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_MODIFIED,
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val modifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(collection, id)
                val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "Video_$id" }
                val rawTitle = cursor.getString(titleCol).orEmpty()
                val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }
                val folderId = if (bucketIdCol >= 0) {
                    cursor.getString(bucketIdCol).orEmpty().ifBlank { "root" }
                } else {
                    "root"
                }
                val folderName = if (bucketNameCol >= 0) {
                    cursor.getString(bucketNameCol).orEmpty().ifBlank { "Penyimpanan" }
                } else {
                    "Penyimpanan"
                }
                val duration = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "video/*"
                val modified = if (modifiedCol >= 0) cursor.getLong(modifiedCol).coerceAtLeast(0L) else 0L
                val ext = extractExtension(displayName, mimeType)

                result.add(
                    LocalVideoItem(
                        id = id,
                        uri = contentUri,
                        title = title,
                        displayName = displayName,
                        folderId = folderId,
                        folderName = folderName,
                        durationMillis = duration,
                        sizeBytes = size,
                        width = width,
                        height = height,
                        mimeType = mimeType,
                        extension = ext,
                        dateModifiedSeconds = modified,
                    ),
                )
            }
        }

        result
    }

    fun groupFolders(videos: List<LocalVideoItem>): List<VideoFolder> {
        return videos
            .groupBy { it.folderId }
            .map { (folderId, items) ->
                VideoFolder(
                    id = folderId,
                    name = items.firstOrNull()?.folderName ?: "Penyimpanan",
                    videoCount = items.size,
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                )
            }
            .sortedByDescending { it.videoCount }
    }

    fun resolveSafDisplayName(uri: Uri): String {
        val fromCursor = try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
        return fromCursor?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Video Lokal"
    }

    private fun extractExtension(displayName: String, mimeType: String): String {
        val dotExt = displayName.substringAfterLast('.', "").uppercase()
        if (dotExt.isNotBlank() && dotExt.length <= 5) return dotExt
        return when {
            mimeType.contains("matroska", ignoreCase = true) -> "MKV"
            mimeType.contains("mp4", ignoreCase = true) -> "MP4"
            mimeType.contains("webm", ignoreCase = true) -> "WEBM"
            mimeType.contains("avi", ignoreCase = true) || mimeType.contains("msvideo", ignoreCase = true) -> "AVI"
            mimeType.contains("quicktime", ignoreCase = true) -> "MOV"
            else -> "VIDEO"
        }
    }
}
