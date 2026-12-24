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

/** A non-finite angle leaves the current rotation as it is: neither summed in nor reset. */
@OptIn(ExperimentalCoroutinesApi::class)
class OverlayRotationKeptOnNotFiniteTest {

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
        flashlightController = KeptRotationFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    @Test
    fun nanAngleKeepsANonZeroRotation() {
        val viewModel = createViewModel()
        viewModel.onOverlayRotate(15f)

        viewModel.onOverlayRotate(Float.NaN)
        assertEquals(15f, viewModel.uiState.value.overlayRotation, 0.001f)

        viewModel.onOverlayRotate(30f)
        assertEquals(45f, viewModel.uiState.value.overlayRotation, 0.001f)
    }

    @Test
    fun negativeInfiniteAngleIsIgnored() {
        val viewModel = createViewModel()
        viewModel.onOverlayRotate(15f)

        viewModel.onOverlayRotate(Float.NEGATIVE_INFINITY)

        assertEquals(15f, viewModel.uiState.value.overlayRotation, 0.001f)
    }

    @Test
    fun gestureWithInfiniteRotationKeepsRotationAndAppliesPan() {
        val viewModel = createViewModel()
        viewModel.onOverlayRotate(15f)

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset(10f, 20f), 1f, Float.POSITIVE_INFINITY)

        val state = viewModel.uiState.value
        assertEquals(15f, state.overlayRotation, 0.001f)
        assertEquals(10f, state.overlayOffset.x, 0.001f)
        assertEquals(20f, state.overlayOffset.y, 0.001f)
    }

    @Test
    fun gestureWithRealRotationStillAccumulates() {
        val viewModel = createViewModel()

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset.Zero, 1f, 30f)
        viewModel.onOverlayGesture(Offset(100f, 100f), Offset.Zero, 1f, -10f)

        assertEquals(20f, viewModel.uiState.value.overlayRotation, 0.001f)
    }
}

private class KeptRotationFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
