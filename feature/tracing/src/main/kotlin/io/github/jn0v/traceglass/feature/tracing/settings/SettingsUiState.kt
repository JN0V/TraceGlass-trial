package io.github.jn0v.traceglass.feature.tracing.settings

import io.github.jn0v.traceglass.core.session.DEFAULT_TIMELAPSE_FPS
import io.github.jn0v.traceglass.core.session.DEFAULT_TIMELAPSE_INTERVAL_SECONDS
import io.github.jn0v.traceglass.core.session.GridMode

data class SettingsUiState(
    val audioFeedbackEnabled: Boolean = false,
    val breakReminderEnabled: Boolean = false,
    val breakReminderIntervalMinutes: Int = 30,
    val perspectiveCorrectionEnabled: Boolean = true,
    val gridMode: GridMode = GridMode.OFF,
    val timelapseIntervalSeconds: Int = DEFAULT_TIMELAPSE_INTERVAL_SECONDS,
    val timelapseFps: Int = DEFAULT_TIMELAPSE_FPS,
    val autoStartTimelapse: Boolean = true
)
