package io.github.jn0v.traceglass.core.session

enum class GridMode { OFF, THIRDS, GOLDEN_RATIO }

/** Time-lapse snapshot interval a fresh install uses, in seconds. */
const val DEFAULT_TIMELAPSE_INTERVAL_SECONDS = 5

/** Shortest time-lapse snapshot interval a person can pick, in seconds. */
const val MIN_TIMELAPSE_INTERVAL_SECONDS = 1

/** Longest time-lapse snapshot interval a person can pick, in seconds. */
const val MAX_TIMELAPSE_INTERVAL_SECONDS = 60

/** Time-lapse video speed a fresh install uses, in frames per second. */
const val DEFAULT_TIMELAPSE_FPS = 10

/** Slowest time-lapse video speed a person can pick, in frames per second. */
const val MIN_TIMELAPSE_FPS = 1

/** Fastest time-lapse video speed a person can pick, in frames per second. */
const val MAX_TIMELAPSE_FPS = 60

data class SettingsData(
    val audioFeedbackEnabled: Boolean = false,
    val breakReminderEnabled: Boolean = false,
    val breakReminderIntervalMinutes: Int = 30,
    val perspectiveCorrectionEnabled: Boolean = true,
    val gridMode: GridMode = GridMode.OFF,
    val timelapseIntervalSeconds: Int = DEFAULT_TIMELAPSE_INTERVAL_SECONDS,
    val timelapseFps: Int = DEFAULT_TIMELAPSE_FPS,
    val autoStartTimelapse: Boolean = true
)

/** Shortest break-reminder interval a person can pick, in minutes. */
const val MIN_BREAK_INTERVAL_MINUTES = 5

/** Longest break-reminder interval a person can pick, in minutes. */
const val MAX_BREAK_INTERVAL_MINUTES = 60
