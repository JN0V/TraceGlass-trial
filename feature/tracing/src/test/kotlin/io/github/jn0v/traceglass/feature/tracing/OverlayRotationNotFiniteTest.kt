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
class OverlayRotationNotFiniteTest {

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
        flashlightController = RotationNotFiniteFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = FakeSessionRepository(),
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    /**
     * An angle that is not a number is ignored.
     * Given an overlay at rotation 0 (a new view model, checked 0 first),
     * When it is rotated by NaN, then by 30,
     * Then its rotation is 30.
     * Clauses: NaN ignored, not summed in (assert 30, NaN fails it);
     * the later real angle still applies (assert 30, not 0).
     * Cheapest cheat: resetting rotation to 0 on NaN also gives 30 here;
     * the scenario allows that from 0, so it stays green.
     */
    @Test
    fun rotationByNaNIsIgnored() {
        val viewModel = createViewModel()
        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)

        viewModel.onOverlayRotate(Float.NaN)
        viewModel.onOverlayRotate(30f)

        assertEquals(30f, viewModel.uiState.value.overlayRotation, 0.001f)
    }

    /**
     * An infinite angle is ignored.
     * Given an overlay at rotation 0,
     * When it is rotated by positive infinity,
     * Then its rotation is still 0.
     * Clauses: infinity not summed in (assert 0; Infinity fails it).
     */
    @Test
    fun rotationByInfinityIsIgnored() {
        val viewModel = createViewModel()
        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)

        viewModel.onOverlayRotate(Float.POSITIVE_INFINITY)

        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)
    }

    /**
     * A gesture whose rotation is not a number still moves the overlay.
     * Given an overlay at rotation 0 and offset (0, 0),
     * When a gesture reports a pan of (10, 20), a zoom of 1 and a rotation of NaN,
     * Then its rotation is still 0 and its offset is (10, 20).
     * Clauses: rotation stays 0 (assert, NaN fails it); pan still applied,
     * not the whole gesture dropped (assert x 10 and y 20).
     */
    @Test
    fun gestureWithNaNRotationKeepsRotationButAppliesPan() {
        val viewModel = createViewModel()
        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)
        assertEquals(Offset.Zero, viewModel.uiState.value.overlayOffset)

        viewModel.onOverlayGesture(Offset(100f, 100f), Offset(10f, 20f), 1f, Float.NaN)

        val state = viewModel.uiState.value
        assertEquals(0f, state.overlayRotation, 0.001f)
        assertEquals(10f, state.overlayOffset.x, 0.001f)
        assertEquals(20f, state.overlayOffset.y, 0.001f)
    }

    /**
     * Real angles still accumulate, as today.
     * Given an overlay at rotation 0,
     * When it is rotated by 30, then by -10,
     * Then its rotation is 20.
     * Clauses: both real angles summed, the negative one too (assert 20;
     * a guard that drops negatives or every angle fails it).
     */
    @Test
    fun realAnglesStillAccumulate() {
        val viewModel = createViewModel()
        assertEquals(0f, viewModel.uiState.value.overlayRotation, 0.001f)

        viewModel.onOverlayRotate(30f)
        viewModel.onOverlayRotate(-10f)

        assertEquals(20f, viewModel.uiState.value.overlayRotation, 0.001f)
    }
}

private class RotationNotFiniteFlashlightController : FlashlightController {
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override val hasFlashlight: Boolean = true
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
