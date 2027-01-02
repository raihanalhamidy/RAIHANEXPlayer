package com.example.feature.player

import android.content.Context
import com.example.R

/**
 * Maps raw technical error messages emitted by MpvPlayerEngine into clean,
 * user-friendly Indonesian copy at the UI layer without altering engine logic.
 */
fun mapPlayerErrorMessage(context: Context, rawMessage: String): String {
    val trimmed = rawMessage.trim()
    if (trimmed.isEmpty()) {
        return context.getString(R.string.player_error_default)
    }

    val lower = trimmed.lowercase()
    val hasSwHint = lower.contains("mediacodec-copy") || lower.contains("coba mode sw")

    val baseMessage = when {
        lower.contains("arm64-v8a") ||
            lower.contains("instance native") ||
            lower.contains("tidak tersedia pada perangkat") ->
            context.getString(R.string.player_error_unsupported_device)

        lower.contains("securityexception") ||
            lower.contains("izin akses") ||
            lower.contains("ditolak") ->
            context.getString(R.string.player_error_permission_denied)

        lower.contains("skema uri") ->
            context.getString(R.string.player_error_unsupported_address)

        lower.contains("timeout") ||
            lower.contains("terlalu lama") ->
            context.getString(R.string.player_error_timeout)

        lower.contains("file video tidak dapat dibuka") ||
            lower.contains("file hilang") ||
            lower.contains("gagal membuka file") ->
            context.getString(R.string.player_error_file_open)

        lower.contains("permukaan render") ||
            lower.contains("surface") ->
            context.getString(R.string.player_error_render)

        lower.contains("terhenti sebelum") ->
            context.getString(R.string.player_error_load_failed)

        lower.contains("tidak dapat didekode") ||
            lower.contains("tidak didukung") ->
            context.getString(R.string.player_error_default)

        else -> context.getString(R.string.player_error_load_failed)
    }

    return if (hasSwHint) {
        "$baseMessage\n${context.getString(R.string.player_error_try_sw_hint)}"
    } else {
        baseMessage
    }
}
