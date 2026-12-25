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
class OverlayDragNotFiniteTest {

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
        flashlightController = DragNotFiniteFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    /**
     * A drag that is not a number is ignored.
     * Given an overlay at offset (0, 0) (a new view model, checked first),
     * When it is dragged by (NaN, 0), then by (10, 20),
     * Then its offset is (10, 20).
     * Clauses: the NaN drag not added in (assert x 10; NaN fails it);
     * the later real drag still applies on both axes (assert x 10 and y 20,
     * not 0). Cheapest cheat: resetting the offset to 0 on NaN also gives
     * (10, 20) from (0, 0); the scenario allows that, so it stays green.
     */
    @Test
    fun dragByNaNIsIgnored() {
        val viewModel = createViewModel()
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)

        viewModel.onOverlayDrag(Offset(Float.NaN, 0f))
        viewModel.onOverlayDrag(Offset(10f, 20f))

        val offset = viewModel.uiState.value.overlayOffset
        assertEquals(10f, offset.x, 0.001f)
        assertEquals(20f, offset.y, 0.001f)
    }

    /**
     * An infinite drag is ignored.
     * Given an overlay at offset (0, 0),
     * When it is dragged by (0, positive infinity),
     * Then its offset is still (0, 0).
     * Clauses: the infinite coordinate not added (assert y 0; infinity fails
     * it); the whole distance ignored, x unchanged (assert x 0).
     */
    @Test
    fun dragByInfinityIsIgnored() {
        val viewModel = createViewModel()
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)

        viewModel.onOverlayDrag(Offset(0f, Float.POSITIVE_INFINITY))

        val offset = viewModel.uiState.value.overlayOffset
        assertEquals(0f, offset.y, 0.001f)
        assertEquals(0f, offset.x, 0.001f)
    }

    /**
     * A gesture whose pan is not a number still turns the overlay.
     * Given an overlay at offset (0, 0) and rotation 0,
     * When a gesture reports a pan of (NaN, 0), a zoom of 1 and a rotation of 30,
     * Then its offset is still (0, 0) and its rotation is 30.
     * Clauses: the NaN pan not added (assert x 0; NaN fails it), y kept 0
     * (assert y 0); the rest of the gesture still applies, not the whole
     * gesture dropped (assert rotation 30).
     */
    @Test
    fun gestureWithNaNPanKeepsOffsetButRotates() {
        val viewModel = createViewModel()
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)
        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset(Float.NaN, 0f), 1f, 30f)

        val state = viewModel.uiState.value
        assertEquals(0f, state.overlayOffset.x, 0.001f)
        assertEquals(0f, state.overlayOffset.y, 0.001f)
        assertEquals(30f, state.overlayRotation, 0.001f)
    }

    /**
     * Real drags still add up, as today.
     * Given an overlay at offset (0, 0),
     * When it is dragged by (10, 20), then by (-4, 5),
     * Then its offset is (6, 25).
     * Clauses: both drags summed, the negative coordinate too (assert x 6;
     * a guard dropping negatives or every drag fails it); y summed (assert 25).
     */
    @Test
    fun realDragsStillAddUp() {
        val viewModel = createViewModel()
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)

        viewModel.onOverlayDrag(Offset(10f, 20f))
        viewModel.onOverlayDrag(Offset(-4f, 5f))

        val offset = viewModel.uiState.value.overlayOffset
        assertEquals(6f, offset.x, 0.001f)
        assertEquals(25f, offset.y, 0.001f)
    }
}

private class DragNotFiniteFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
