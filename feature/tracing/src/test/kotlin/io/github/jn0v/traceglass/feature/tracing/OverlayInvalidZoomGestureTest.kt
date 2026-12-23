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
class OverlayInvalidZoomGestureTest {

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
        flashlightController = InvalidZoomFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    @Test
    fun gestureWithInvalidZoomKeepsScaleButAppliesPanAndRotation() {
        for (zoom in listOf(0f, -2f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val viewModel = createViewModel()
            // Off-center centroid: a zoom applied would also shift the offset.
            viewModel.onOverlayGesture(Offset(100f, 100f), Offset(10f, 20f), zoom, 5f)

            val state = viewModel.uiState.value
            assertEquals(1f, state.overlayScale, 0.001f, "scale for zoom $zoom")
            assertEquals(10f, state.overlayOffset.x, 0.001f, "offset x for zoom $zoom")
            assertEquals(20f, state.overlayOffset.y, 0.001f, "offset y for zoom $zoom")
            assertEquals(5f, state.overlayRotation, 0.001f, "rotation for zoom $zoom")
        }
    }

    @Test
    fun infiniteScaleFactorIsIgnored() {
        val viewModel = createViewModel()

        viewModel.onOverlayScale(Float.POSITIVE_INFINITY)

        assertEquals(1f, viewModel.uiState.value.overlayScale, 0.001f)
    }

    @Test
    fun gestureWithRealZoomStillScales() {
        val viewModel = createViewModel()

        viewModel.onOverlayGesture(Offset(540f, 960f), Offset.Zero, 2f, 0f)

        assertEquals(2f, viewModel.uiState.value.overlayScale, 0.001f)
    }
}

private class InvalidZoomFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
