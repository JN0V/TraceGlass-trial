package io.github.jn0v.traceglass.feature.tracing

import io.github.jn0v.traceglass.core.camera.FlashlightController
import io.github.jn0v.traceglass.core.overlay.OverlayTransformCalculator
import io.github.jn0v.traceglass.core.overlay.TrackingStateManager
import io.github.jn0v.traceglass.feature.tracing.settings.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewportZoomNotANumberTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createLockedViewModel(): TracingViewModel {
        val viewModel = TracingViewModel(
            flashlightController = ViewportZoomTestFlashlightController(),
            trackingStateManager = TrackingStateManager(),
            sessionRepository = FakeSessionRepository(),
            settingsRepository = FakeSettingsRepository(),
            transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher
        )
        viewModel.setViewDimensions(1080f, 1920f)
        viewModel.onToggleLock()
        return viewModel
    }

    // A zoom factor that is not a number is ignored.
    // Given a locked overlay at viewport zoom 1,
    // When the viewport is zoomed by NaN,
    // Then its zoom is still 1, and its pan is still 0 by 0.
    // Clauses: locked (onToggleLock, checked); zoom 1 at the start (checked);
    // the NaN is dropped: the zoom is exactly 1, not NaN (assertEquals fails on NaN);
    // the pan is 0 on x and 0 on y (two assertions).
    // Cheapest cheat: coercing a NaN product to 5 or to some other bound
    // gives a zoom other than 1, and the first Then assertion fails.
    @Test
    fun viewportZoomByNaNIsIgnored() {
        val viewModel = createLockedViewModel()
        assertTrue(viewModel.uiState.value.isOverlayLocked)
        assertEquals(1f, viewModel.uiState.value.viewportZoom)

        viewModel.onViewportZoom(Float.NaN)

        assertEquals(1f, viewModel.uiState.value.viewportZoom)
        assertEquals(0f, viewModel.uiState.value.viewportPanX)
        assertEquals(0f, viewModel.uiState.value.viewportPanY)
    }

    // A real zoom still applies after it.
    // Given a locked overlay zoomed by NaN,
    // When the viewport is zoomed by 2,
    // Then its zoom is 2.
    // Clauses: locked (checked); the NaN zoom happened first (setup);
    // the later real factor multiplies in: exactly 2, not NaN, not 1.
    // Cheapest cheat: ignoring every zoom once a NaN came in leaves 1,
    // and resetting to a bound leaves 5 (or 2 * 5 clamped to 5); both fail.
    @Test
    fun realViewportZoomStillAppliesAfterNaN() {
        val viewModel = createLockedViewModel()
        assertTrue(viewModel.uiState.value.isOverlayLocked)
        viewModel.onViewportZoom(Float.NaN)

        viewModel.onViewportZoom(2f)

        assertEquals(2f, viewModel.uiState.value.viewportZoom)
    }

    // The zoom is still clamped (kept as today).
    // Given a locked overlay at viewport zoom 1,
    // When the viewport is zoomed by 10,
    // Then its zoom is 5.
    // Clauses: locked (checked); zoom 1 at the start (checked);
    // the product 10 is clamped to exactly 5.
    // Cheapest cheat: a guard that drops factors above some bound leaves 1, and fails.
    @Test
    fun viewportZoomIsStillClampedToFive() {
        val viewModel = createLockedViewModel()
        assertTrue(viewModel.uiState.value.isOverlayLocked)
        assertEquals(1f, viewModel.uiState.value.viewportZoom)

        viewModel.onViewportZoom(10f)

        assertEquals(5f, viewModel.uiState.value.viewportZoom)
    }
}

private class ViewportZoomTestFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
