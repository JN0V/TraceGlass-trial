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
class OverlayGesturePanNotFiniteTest {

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
        flashlightController = GesturePanFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    @Test
    fun gestureWithInfinitePanKeepsOffsetThenRealPanApplies() {
        val viewModel = createViewModel()

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset(5f, Float.NEGATIVE_INFINITY), 1f, 0f)
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset(10f, 20f), 1f, 0f)
        val offset = viewModel.uiState.value.overlayOffset
        assertEquals(10f, offset.x, 0.001f)
        assertEquals(20f, offset.y, 0.001f)
    }

    @Test
    fun dragByNegativeInfinityOnXIsIgnoredWhole() {
        val viewModel = createViewModel()
        viewModel.onOverlayDrag(Offset(3f, 4f))

        viewModel.onOverlayDrag(Offset(Float.NEGATIVE_INFINITY, 7f))

        val offset = viewModel.uiState.value.overlayOffset
        assertEquals(3f, offset.x, 0.001f)
        assertEquals(4f, offset.y, 0.001f)
    }
}

private class GesturePanFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
