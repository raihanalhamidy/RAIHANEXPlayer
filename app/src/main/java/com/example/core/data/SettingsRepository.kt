package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.theme.ThemePresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.raihanexSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "raihanex_settings",
)

/**
 * Persistent user settings repository backed by Preferences DataStore.
 */
class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.raihanexSettingsStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val presetId = prefs[KEY_THEME_PRESET_ID] ?: ThemePresets.ObsidianCrimson.id
            val seekStep = (prefs[KEY_SEEK_STEP_SECONDS] ?: AppSettings.DEFAULT_SEEK_STEP_SECONDS)
                .coerceIn(AppSettings.MIN_SEEK_STEP_SECONDS, AppSettings.MAX_SEEK_STEP_SECONDS)
            val decoderMode = DecoderMode.fromStoredKey(prefs[KEY_DECODER_MODE])

            AppSettings(
                themePresetId = presetId,
                seekStepSeconds = seekStep,
                decoderMode = decoderMode,
            )
        }

    suspend fun setThemePreset(presetId: String) {
        val validId = ThemePresets.all.firstOrNull { it.id == presetId }?.id
            ?: ThemePresets.ObsidianCrimson.id
        context.raihanexSettingsStore.edit { prefs ->
            prefs[KEY_THEME_PRESET_ID] = validId
        }
    }

    suspend fun setSeekStepSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            AppSettings.MIN_SEEK_STEP_SECONDS,
            AppSettings.MAX_SEEK_STEP_SECONDS,
        )
        context.raihanexSettingsStore.edit { prefs ->
            prefs[KEY_SEEK_STEP_SECONDS] = clamped
        }
    }

    suspend fun setDecoderMode(mode: DecoderMode) {
        context.raihanexSettingsStore.edit { prefs ->
            prefs[KEY_DECODER_MODE] = mode.name
        }
    }

    companion object {
        private val KEY_THEME_PRESET_ID = stringPreferencesKey("theme_preset_id")
        private val KEY_SEEK_STEP_SECONDS = intPreferencesKey("seek_step_seconds")
        private val KEY_DECODER_MODE = stringPreferencesKey("decoder_mode")
    }
}
