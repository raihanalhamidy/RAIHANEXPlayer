package com.example.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.data.AppSettings
import com.example.core.data.DecoderMode
import com.example.core.data.SettingsRepository
import com.example.core.data.SubtitleBackgroundColor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application.applicationContext)

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppSettings(),
        )

    fun selectThemePreset(presetId: String) {
        viewModelScope.launch {
            repository.setThemePreset(presetId)
        }
    }

    fun selectSeekStep(seconds: Int) {
        viewModelScope.launch {
            repository.setSeekStepSeconds(seconds)
        }
    }

    fun selectDecoderMode(mode: DecoderMode) {
        viewModelScope.launch {
            repository.setDecoderMode(mode)
        }
    }

    fun selectSubtitleBackgroundColor(color: SubtitleBackgroundColor) {
        viewModelScope.launch {
            repository.setSubtitleBackgroundColor(color)
        }
    }

    fun setSubtitleBackgroundOpacity(opacityPercent: Int) {
        viewModelScope.launch {
            repository.setSubtitleBackgroundOpacity(opacityPercent)
        }
    }

    fun setSubtitleAssOverride(overrideAss: Boolean) {
        viewModelScope.launch {
            repository.setSubtitleAssOverride(overrideAss)
        }
    }
}
