package com.example.core.data

import com.example.core.theme.ThemePreset
import com.example.core.theme.ThemePresets
import java.util.Locale

enum class DecoderMode(
    val mpvValue: String,
    val shortBadge: String,
    val displayTitle: String,
    val description: String,
) {
    AUTO_HW(
        mpvValue = "mediacodec-copy",
        shortBadge = "HW+",
        displayTitle = "Auto (HW+)",
        description = "Decoder perangkat keras stabil (hwdec=mediacodec-copy) untuk efisiensi baterai.",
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

enum class SubtitleBackgroundColor(
    val storageKey: String,
    val displayName: String,
    val rgbHex: String,
    val previewRgbColor: Long,
) {
    TRANSPARENT(
        storageKey = "transparent",
        displayName = "Transparan",
        rgbHex = "000000",
        previewRgbColor = 0xFF000000L,
    ),
    BLACK(
        storageKey = "black",
        displayName = "Hitam",
        rgbHex = "000000",
        previewRgbColor = 0xFF000000L,
    ),
    DARK_GRAY(
        storageKey = "dark_gray",
        displayName = "Abu Gelap",
        rgbHex = "1F2937",
        previewRgbColor = 0xFF1F2937L,
    ),
    NAVY(
        storageKey = "navy",
        displayName = "Biru Tua",
        rgbHex = "0F172A",
        previewRgbColor = 0xFF0F172AL,
    );

    /**
     * Converts color preset and opacity percentage (0..100) into libmpv #AARRGGBB hex format.
     */
    fun toMpvArgbHex(opacityPercent: Int): String {
        val clamped = opacityPercent.coerceIn(0, 100)
        if (this == TRANSPARENT || clamped == 0) return "#00000000"
        val alpha = (clamped * 255 + 50) / 100
        return String.format(Locale.US, "#%02X%s", alpha.coerceIn(0, 255), rgbHex)
    }

    companion object {
        fun fromStoredKey(key: String?): SubtitleBackgroundColor {
            return entries.firstOrNull { it.name == key || it.storageKey == key } ?: TRANSPARENT
        }
    }
}

data class SubtitleStyleSettings(
    val backgroundColor: SubtitleBackgroundColor = SubtitleBackgroundColor.TRANSPARENT,
    val backgroundOpacityPercent: Int = DEFAULT_OPACITY_PERCENT,
    val overrideAss: Boolean = false,
) {
    val mpvSubBackColor: String
        get() = backgroundColor.toMpvArgbHex(backgroundOpacityPercent)

    val mpvAssOverride: String
        get() = if (overrideAss) "force" else "no"

    val hasVisibleBackground: Boolean
        get() = backgroundColor != SubtitleBackgroundColor.TRANSPARENT && backgroundOpacityPercent > 0

    companion object {
        const val DEFAULT_OPACITY_PERCENT = 0
        const val MIN_OPACITY_PERCENT = 0
        const val MAX_OPACITY_PERCENT = 100
    }
}

data class AppSettings(
    val themePresetId: String = ThemePresets.ObsidianCrimson.id,
    val seekStepSeconds: Int = DEFAULT_SEEK_STEP_SECONDS,
    val decoderMode: DecoderMode = DecoderMode.AUTO_HW,
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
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
