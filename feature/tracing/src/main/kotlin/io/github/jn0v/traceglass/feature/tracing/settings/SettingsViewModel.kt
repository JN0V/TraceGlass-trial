package io.github.jn0v.traceglass.feature.tracing.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jn0v.traceglass.core.session.GridMode
import io.github.jn0v.traceglass.core.session.MAX_TIMELAPSE_FPS
import io.github.jn0v.traceglass.core.session.MAX_TIMELAPSE_INTERVAL_SECONDS
import io.github.jn0v.traceglass.core.session.MIN_TIMELAPSE_FPS
import io.github.jn0v.traceglass.core.session.MIN_TIMELAPSE_INTERVAL_SECONDS
import io.github.jn0v.traceglass.core.session.MAX_BREAK_INTERVAL_MINUTES
import io.github.jn0v.traceglass.core.session.MIN_BREAK_INTERVAL_MINUTES
import io.github.jn0v.traceglass.core.session.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        repository.settingsData
            .onEach { data ->
                _uiState.update {
                    it.copy(
                        audioFeedbackEnabled = data.audioFeedbackEnabled,
                        breakReminderEnabled = data.breakReminderEnabled,
                        breakReminderIntervalMinutes = data.breakReminderIntervalMinutes,
                        perspectiveCorrectionEnabled = data.perspectiveCorrectionEnabled,
                        gridMode = data.gridMode,
                        timelapseIntervalSeconds = data.timelapseIntervalSeconds,
                        timelapseFps = data.timelapseFps,
                        autoStartTimelapse = data.autoStartTimelapse
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    fun onAudioFeedbackToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAudioFeedbackEnabled(enabled)
        }
    }

    fun onBreakReminderToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBreakReminderEnabled(enabled)
        }
    }

    fun onBreakIntervalChanged(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_INTERVAL, MAX_INTERVAL)
        viewModelScope.launch {
            repository.setBreakReminderIntervalMinutes(clamped)
        }
    }

    fun onPerspectiveCorrectionToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPerspectiveCorrectionEnabled(enabled)
        }
    }

    fun onGridChanged(mode: GridMode) {
        viewModelScope.launch {
            repository.setGridMode(mode)
        }
    }

    fun onTimelapseIntervalChanged(seconds: Int) {
        viewModelScope.launch { repository.setTimelapseIntervalSeconds(
                seconds.coerceIn(MIN_TIMELAPSE_INTERVAL_SECONDS, MAX_TIMELAPSE_INTERVAL_SECONDS)
            ) }
    }

    fun onTimelapseFpsChanged(fps: Int) {
        viewModelScope.launch { repository.setTimelapseFps(fps.coerceIn(MIN_TIMELAPSE_FPS, MAX_TIMELAPSE_FPS)) }
    }

    fun onAutoStartTimelapseToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoStartTimelapse(enabled)
        }
    }

    companion object {
        const val MIN_INTERVAL = MIN_BREAK_INTERVAL_MINUTES
        const val MAX_INTERVAL = MAX_BREAK_INTERVAL_MINUTES
    }
}
