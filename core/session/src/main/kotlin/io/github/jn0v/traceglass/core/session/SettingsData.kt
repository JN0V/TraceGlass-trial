package io.github.jn0v.traceglass.core.session

enum class GridMode { OFF, THIRDS, GOLDEN_RATIO }

data class SettingsData(
    val audioFeedbackEnabled: Boolean = false,
    val breakReminderEnabled: Boolean = false,
    val breakReminderIntervalMinutes: Int = 30,
    val perspectiveCorrectionEnabled: Boolean = true,
    val gridMode: GridMode = GridMode.OFF,
    val timelapseIntervalSeconds: Int = 5,
    val timelapseFps: Int = 10,
    val autoStartTimelapse: Boolean = true
)

/** Shortest break-reminder interval a person can pick, in minutes. */
const val MIN_BREAK_INTERVAL_MINUTES = 5

/** Longest break-reminder interval a person can pick, in minutes. */
const val MAX_BREAK_INTERVAL_MINUTES = 60
