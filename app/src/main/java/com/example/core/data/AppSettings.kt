package com.example.core.data

import com.example.core.theme.ThemePreset
import com.example.core.theme.ThemePresets

enum class DecoderMode(
    val mpvValue: String,
    val shortBadge: String,
    val displayTitle: String,
    val description: String,
) {
    AUTO_HW(
        mpvValue = "auto-safe",
        shortBadge = "HW+",
        displayTitle = "Auto (HW+)",
        description = "Decoder perangkat keras aman (hwdec=auto-safe) untuk efisiensi baterai.",
    ),
    SOFTWARE(
        mpvValue = "no",
        shortBadge = "SW",
        displayTitle = "Software (SW)",
        description = "Decoder perangkat lunak CPU (hwdec=no) untuk file MKV/codec yang bandel.",
    );

    companion object {
        fun fromStoredKey(key: String?): DecoderMode {
            return entries.firstOrNull { it.name == key || it.mpvValue == key } ?: AUTO_HW
        }
    }
}

data class AppSettings(
    val themePresetId: String = ThemePresets.ObsidianCrimson.id,
    val seekStepSeconds: Int = DEFAULT_SEEK_STEP_SECONDS,
    val decoderMode: DecoderMode = DecoderMode.AUTO_HW,
) {
    val themePreset: ThemePreset
        get() = ThemePresets.all.firstOrNull { it.id == themePresetId } ?: ThemePresets.ObsidianCrimson

    companion object {
        const val DEFAULT_SEEK_STEP_SECONDS = 10
        const val MIN_SEEK_STEP_SECONDS = 1
        const val MAX_SEEK_STEP_SECONDS = 300
        val SEEK_STEP_PRESETS: List<Int> = listOf(5, 10, 15, 30)
    }
}
