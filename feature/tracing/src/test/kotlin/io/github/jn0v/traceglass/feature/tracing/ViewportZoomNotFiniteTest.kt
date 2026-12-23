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
class ViewportZoomNotFiniteTest {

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
            flashlightController = ViewportZoomInfTestFlashlightController(),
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

    @Test
    fun viewportZoomByInfinityIsIgnored() {
        val viewModel = createLockedViewModel()
        assertTrue(viewModel.uiState.value.isOverlayLocked)

        viewModel.onViewportZoom(Float.POSITIVE_INFINITY)
        assertEquals(1f, viewModel.uiState.value.viewportZoom)

        viewModel.onViewportZoom(Float.NEGATIVE_INFINITY)
        assertEquals(1f, viewModel.uiState.value.viewportZoom)

        viewModel.onViewportZoom(2f)
        assertEquals(2f, viewModel.uiState.value.viewportZoom)
    }
}

private class ViewportZoomInfTestFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
