package io.github.jn0v.traceglass.feature.tracing

import io.github.jn0v.traceglass.core.camera.FlashlightController
import io.github.jn0v.traceglass.core.cv.MarkerResult
import io.github.jn0v.traceglass.core.overlay.OverlayTransformCalculator
import io.github.jn0v.traceglass.feature.tracing.settings.FakeSettingsRepository
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

/** The break reminder's timer uses the 5 to 60 minutes range the settings screen offers. */
@OptIn(ExperimentalCoroutinesApi::class)
class BreakIntervalRangeTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(settings: FakeSettingsRepository): TracingViewModel {
        val flashlight = object : FlashlightController {
            override val hasFlashlight: Boolean = false
            override val isTorchOn: StateFlow<Boolean> = MutableStateFlow(false)
            override fun toggleTorch() {}
        }
        return TracingViewModel(
            flashlightController = flashlight,
            sessionRepository = FakeSessionRepository(),
            settingsRepository = settings,
            transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
            frameAnalyzer = FrameAnalyzer(markerDetector = object : io.github.jn0v.traceglass.core.cv.MarkerDetector {
                override fun detect(
                    frameBuffer: java.nio.ByteBuffer, width: Int, height: Int,
                    rowStride: Int, rotation: Int
                ) = MarkerResult(emptyList(), 0L)
            }),
            timelapseOps = TimelapseOperations(
                snapshotStorage = mockk(relaxed = true),
                compiler = mockk(relaxed = true),
                exporter = mockk(relaxed = true),
                sharer = mockk(relaxed = true),
                cacheDir = File(System.getProperty("java.io.tmpdir"))
            ),
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher
        )
    }

    // Given an interval of 0 minutes, When a session is traced, Then the reminder waits 5 minutes, not 1
    @Test
    fun `an interval of 0 minutes waits 5 minutes`() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository().apply {
            setBreakReminderEnabled(true)
            setBreakReminderIntervalMinutes(0)
        }
        val vm = createViewModel(settings)
        testDispatcher.scheduler.runCurrent()

        vm.onToggleSession()
        testDispatcher.scheduler.advanceTimeBy(5 * 60_000L - 1)
        assertFalse(vm.uiState.value.showBreakReminder)
        testDispatcher.scheduler.advanceTimeBy(2)
        assertTrue(vm.uiState.value.showBreakReminder)
    }

    // Given an interval of 500 minutes, When a session is traced, Then the reminder waits 60 minutes, not 120
    @Test
    fun `an interval of 500 minutes waits 60 minutes`() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository().apply {
            setBreakReminderEnabled(true)
            setBreakReminderIntervalMinutes(500)
        }
        val vm = createViewModel(settings)
        testDispatcher.scheduler.runCurrent()

        vm.onToggleSession()
        testDispatcher.scheduler.advanceTimeBy(60 * 60_000L - 1)
        assertFalse(vm.uiState.value.showBreakReminder)
        testDispatcher.scheduler.advanceTimeBy(2)
        assertTrue(vm.uiState.value.showBreakReminder)
    }
}
