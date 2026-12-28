package io.github.jn0v.traceglass.feature.tracing

import androidx.compose.ui.geometry.Offset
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OverlayScaleFactorTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): TracingViewModel = TracingViewModel(
        flashlightController = ScaleTestFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    // A scale factor of 0 is ignored.
    // Given an overlay at scale 1 (a new view model, unlocked),
    // When it is scaled by 0, then by 2,
    // Then its scale is 2.
    // Clauses: the scale starts at 1 (fresh view model, checked first);
    // the 0 is dropped, not multiplied in (otherwise 0 * 2 = 0);
    // the later real factor still applies (exactly 2, not 1).
    // Cheapest cheat: clamping 0 to a tiny minimum gives a scale near 0, not 2.
    @Test
    fun scaleFactorOfZeroIsIgnored() {
        val viewModel = createViewModel()
        assertEquals(1f, viewModel.uiState.value.overlayScale, 0.001f)

        viewModel.onOverlayScale(0f)
        viewModel.onOverlayScale(2f)

        assertEquals(2f, viewModel.uiState.value.overlayScale, 0.001f)
    }

    // A negative or not-a-number factor is ignored.
    // Given an overlay at scale 1,
    // When it is scaled by -1, then by NaN,
    // Then its scale is still 1.
    // Clauses: -1 dropped (otherwise the scale is -1);
    // NaN dropped (otherwise the scale is NaN, and assertEquals fails on NaN).
    // Cheapest cheat: ignoring only 0 leaves -1 and NaN, and the check fails.
    @Test
    fun negativeOrNaNScaleFactorIsIgnored() {
        val viewModel = createViewModel()

        viewModel.onOverlayScale(-1f)
        viewModel.onOverlayScale(Float.NaN)

        assertEquals(1f, viewModel.uiState.value.overlayScale, 0.001f)
    }

    // A pinch zoom of 0 is ignored.
    // Given an overlay at scale 1,
    // When a gesture reports a zoom of 0 (at the view center, no pan, no rotation),
    // Then its scale is still 1.
    // Clauses: a zoom of 0 from the gesture path, not onOverlayScale, is dropped
    // (otherwise the scale is 0).
    // Cheapest cheat: guarding only onOverlayScale leaves the gesture at 0.
    @Test
    fun pinchZoomOfZeroIsIgnored() {
        val viewModel = createViewModel()
        val viewCenter = Offset(540f, 960f)

        viewModel.onOverlayGesture(viewCenter, Offset.Zero, 0f, 0f)

        assertEquals(1f, viewModel.uiState.value.overlayScale, 0.001f)
    }

    // Real factors still accumulate (kept as today).
    // Given an overlay at scale 1,
    // When it is scaled by 2, then by 0.5,
    // Then its scale is 1.
    // Clauses: both positive factors multiply in (2 * 0.5 = 1).
    // Cheapest cheat: a guard that drops every factor also gives 1, but
    // the first test (0 then 2 gives 2) refuses that change.
    @Test
    fun realScaleFactorsStillAccumulate() {
        val viewModel = createViewModel()

        viewModel.onOverlayScale(2f)
        assertEquals(2f, viewModel.uiState.value.overlayScale, 0.001f)
        viewModel.onOverlayScale(0.5f)

        assertEquals(1f, viewModel.uiState.value.overlayScale, 0.001f)
    }
}

private class ScaleTestFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
