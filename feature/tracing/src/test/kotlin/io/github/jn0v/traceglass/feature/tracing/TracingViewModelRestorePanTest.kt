package io.github.jn0v.traceglass.feature.tracing

import android.net.Uri
import io.github.jn0v.traceglass.core.camera.FlashlightController
import io.github.jn0v.traceglass.core.overlay.OverlayTransformCalculator
import io.github.jn0v.traceglass.core.overlay.TrackingStateManager
import io.github.jn0v.traceglass.core.session.SessionData
import io.github.jn0v.traceglass.feature.tracing.settings.FakeSettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A resumed session's viewport pan is held within the bounds its zoom allows,
 * the same bounds a pan gesture uses: (zoom - 1) * view size / 2 on each axis.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TracingViewModelRestorePanTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val fakeUri = mockk<Uri>()
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns fakeUri
        every { fakeUri.toString() } returns "file:///data/ref"
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class)
        Dispatchers.resetMain()
    }

    /**
     * Given a saved locked session at [zoom] with a pan of ([panX], [panY]),
     * When it is resumed on a 1080 by 1920 view,
     * returns the view model after the resume was accepted.
     */
    private suspend fun resumeSavedSession(zoom: Float, panX: Float, panY: Float): TracingViewModel {
        val repo = FakeSessionRepository()
        repo.save(
            SessionData(
                imageUri = "file:///data/ref",
                isOverlayLocked = true,
                viewportZoom = zoom,
                viewportPanX = panX,
                viewportPanY = panY
            )
        )
        val viewModel = TracingViewModel(
            flashlightController = RestorePanFlashlightController(),
            trackingStateManager = TrackingStateManager(),
            sessionRepository = repo,
            settingsRepository = FakeSettingsRepository(),
            transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher
        )
        viewModel.setViewDimensions(1080f, 1920f)
        viewModel.restoreSession()
        viewModel.onResumeSessionAccepted()
        return viewModel
    }

    /**
     * Scenario: a pan beyond zoom 1 is reset.
     * Given a saved locked session at zoom 1 with a pan of (500, -800)
     * When it is resumed on a 1080 by 1920 view
     * Then its pan is (0, 0)
     *
     * Clauses:
     * - saved, locked, zoom 1, pan (500, -800): the session saved in the fake repository
     * - resumed on 1080 x 1920: setViewDimensions then onResumeSessionAccepted
     * - pan X is 0: assertEquals on viewportPanX (fails today: 500 kept)
     * - pan Y is 0: assertEquals on viewportPanY (fails today: -800 kept)
     * - the session is still locked at zoom 1: asserted after, so a change that
     *   drops the lock or the zoom to dodge the clamp is caught
     * Cheapest cheat: reset the pan to zero always; the clamped and kept scenarios refuse it.
     */
    @Test
    fun `a pan beyond zoom 1 is reset`() = runTest(testDispatcher) {
        val viewModel = resumeSavedSession(zoom = 1f, panX = 500f, panY = -800f)

        val state = viewModel.uiState.value
        assertEquals(0f, state.viewportPanX, 0.01f)
        assertEquals(0f, state.viewportPanY, 0.01f)
        assertEquals(true, state.isOverlayLocked)
        assertEquals(1f, state.viewportZoom, 0.01f)
    }

    /**
     * Scenario: a pan beyond zoom 2 is clamped.
     * Given a saved locked session at zoom 2 with a pan of (900, -1200)
     * When it is resumed on a 1080 by 1920 view
     * Then its pan is (540, -960)
     *
     * Clauses:
     * - zoom 2, pan (900, -1200): the saved session
     * - bounds from the 1080 x 1920 view: (2 - 1) * 1080 / 2 = 540, (2 - 1) * 1920 / 2 = 960
     * - pan X clamped to 540: assertEquals on viewportPanX (fails today: 900)
     * - pan Y clamped to -960, sign kept: assertEquals on viewportPanY (fails today: -1200)
     * - zoom kept at 2: asserted after
     * Cheapest cheat: reset to zero; refused by the 540 / -960 values.
     */
    @Test
    fun `a pan beyond zoom 2 is clamped`() = runTest(testDispatcher) {
        val viewModel = resumeSavedSession(zoom = 2f, panX = 900f, panY = -1200f)

        val state = viewModel.uiState.value
        assertEquals(540f, state.viewportPanX, 0.01f)
        assertEquals(-960f, state.viewportPanY, 0.01f)
        assertEquals(2f, state.viewportZoom, 0.01f)
    }

    /**
     * Scenario: a pan within its zoom is kept.
     * Given a saved locked session at zoom 2 with a pan of (300, -400)
     * When it is resumed on a 1080 by 1920 view
     * Then its pan is (300, -400)
     *
     * Clauses:
     * - zoom 2, pan (300, -400), within the bounds (540, 960): the saved session
     * - pan X kept at 300: assertEquals on viewportPanX
     * - pan Y kept at -400: assertEquals on viewportPanY
     * Cheapest cheat: none that also passes the two scenarios above; this one
     * already holds on the base and guards against over-clamping.
     */
    @Test
    fun `a pan within its zoom is kept`() = runTest(testDispatcher) {
        val viewModel = resumeSavedSession(zoom = 2f, panX = 300f, panY = -400f)

        val state = viewModel.uiState.value
        assertEquals(300f, state.viewportPanX, 0.01f)
        assertEquals(-400f, state.viewportPanY, 0.01f)
    }
}

private class RestorePanFlashlightController : FlashlightController {
    override val hasFlashlight: Boolean = true
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
