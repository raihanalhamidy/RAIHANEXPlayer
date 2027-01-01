package com.example.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared Storage Access Framework (SAF) helpers used by local video and M3U playlist flows.
 */
object SafUriHelper {

    /**
     * Attempts to persist read access for [uri] so reloads survive app restarts.
     * Safely ignores providers that only grant temporary access.
     */
    fun takePersistableReadPermission(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Provider did not grant persistable access; temporary read may still work
        } catch (_: UnsupportedOperationException) {
            // Provider does not support persistable permissions
        }
    }

    /**
     * Queries OpenableColumns.DISPLAY_NAME on an IO dispatcher so slow SAF providers
     * never block the Main Thread.
     */
    suspend fun resolveDisplayName(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                    } else {
                        null
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }
}
