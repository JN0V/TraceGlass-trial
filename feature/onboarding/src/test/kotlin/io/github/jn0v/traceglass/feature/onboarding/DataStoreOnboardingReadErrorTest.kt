package io.github.jn0v.traceglass.feature.onboarding

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

class DataStoreOnboardingReadErrorTest {

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.e(any(), any<String>(), any()) } returns 0
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    private class ThrowingStore(private val error: Throwable) : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw error }
        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences = transform(emptyPreferences())
    }

    @Test
    fun `unreadable store gives tooltip not shown`() = runTest {
        val repo = DataStoreOnboardingRepository(ThrowingStore(IOException("corrupt")))
        assertFalse(repo.isTooltipShown.first())
    }

    @Test
    fun `an error other than IOException is not hidden`() = runTest {
        val error = IllegalStateException("boom")
        val repo = DataStoreOnboardingRepository(ThrowingStore(error))
        val thrown = assertThrows<IllegalStateException> { repo.isOnboardingCompleted.first() }
        assertSame(error, thrown)
        assertThrows<IllegalStateException> { repo.selectedTier.first() }
        assertThrows<IllegalStateException> { repo.isTooltipShown.first() }
    }
}
