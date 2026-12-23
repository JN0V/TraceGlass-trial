package io.github.jn0v.traceglass.core.session

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DataStoreSettingsBreakIntervalTest {

    @TempDir
    lateinit var tempDir: File

    // Given a break interval of 25 minutes saved, When the settings are read, Then the interval is 25 minutes
    @Test
    fun `break interval of 25 minutes is kept`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempDir, "interval_kept.preferences_pb")
        }
        val repo = DataStoreSettingsRepository(dataStore)
        repo.setBreakReminderIntervalMinutes(25)
        assertEquals(25, repo.settingsData.first().breakReminderIntervalMinutes)
    }

    // Given the bounds themselves saved, When the settings are read, Then they are kept
    @Test
    fun `break intervals of 5 and 60 minutes are kept`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempDir, "interval_bounds.preferences_pb")
        }
        val repo = DataStoreSettingsRepository(dataStore)
        repo.setBreakReminderIntervalMinutes(5)
        assertEquals(5, repo.settingsData.first().breakReminderIntervalMinutes)
        repo.setBreakReminderIntervalMinutes(60)
        assertEquals(60, repo.settingsData.first().breakReminderIntervalMinutes)
    }

    // Given nothing saved, When the settings are read, Then the interval is the default of 30 minutes
    @Test
    fun `break interval is 30 minutes when nothing is saved`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempDir, "interval_default.preferences_pb")
        }
        val repo = DataStoreSettingsRepository(dataStore)
        assertEquals(30, repo.settingsData.first().breakReminderIntervalMinutes)
    }
}
