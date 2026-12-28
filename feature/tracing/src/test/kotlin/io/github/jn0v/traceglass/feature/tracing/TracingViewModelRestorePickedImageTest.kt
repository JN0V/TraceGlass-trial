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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A saved session that holds only the picture just picked in the walkthrough
 * is applied with no resume question; a real session still asks.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TracingViewModelRestorePickedImageTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeUri: Uri

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeUri = mockk()
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns fakeUri
        every { fakeUri.toString() } returns PICTURE
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class)
        Dispatchers.resetMain()
    }

    private fun createViewModel(repo: FakeSessionRepository) = TracingViewModel(
        flashlightController = PickedImageFlashlightController(),
        trackingStateManager = TrackingStateManager(),
        sessionRepository = repo,
        settingsRepository = FakeSettingsRepository(),
        transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
        ioDispatcher = testDispatcher,
        mainDispatcher = testDispatcher
    )

    /**
     * Scenario: straight from the walkthrough.
     * Given a saved session that holds only a picture, every other field at its default
     * When restoreSession() is called
     * Then the picture is shown and showResumeSessionDialog is false
     *
     * Clauses:
     * - only a picture, the rest default: SessionData(imageUri = PICTURE) saved in the fake
     * - no question: assertEquals(false, showResumeSessionDialog) (true today)
     * - the picture is shown: overlayImageUri is the Uri parsed from the saved picture
     * Cheapest cheat: never show the dialog at all; the returning-user test refuses it.
     * Hiding the dialog without applying the data is refused by the picture assertion.
     */
    @Test
    fun `a session holding only a picture is shown with no question`() = runTest(testDispatcher) {
        val repo = FakeSessionRepository()
        repo.save(SessionData(imageUri = PICTURE))
        val viewModel = createViewModel(repo)

        viewModel.restoreSession()

        val state = viewModel.uiState.value
        assertEquals(false, state.showResumeSessionDialog)
        assertEquals(fakeUri, state.overlayImageUri)
    }

    /**
     * Scenario: changes are kept afterwards.
     * Given that picture shown without a question
     * When the opacity is set to 80 %
     * Then the saved session holds the picture and an opacity of 0.8
     *
     * Clauses:
     * - picture shown without a question: saved picture-only session, restoreSession()
     * - opacity set to 80 %: onOpacityChanged(0.8f), then the debounce runs out
     * - saved opacity 0.8: assertEquals on lastSavedData().overlayOpacity
     *   (today the restore never completes, so nothing is saved: 0.5 stays)
     * - saved picture kept: assertEquals on lastSavedData().imageUri
     * Cheapest cheat: mark the restore completed without applying the picture;
     * the save then writes no picture, refused by the imageUri assertion.
     */
    @Test
    fun `changes after the picture is shown are saved`() = runTest(testDispatcher) {
        val repo = FakeSessionRepository()
        repo.save(SessionData(imageUri = PICTURE))
        val viewModel = createViewModel(repo)
        viewModel.restoreSession()

        viewModel.onOpacityChanged(0.8f)
        testDispatcher.scheduler.advanceUntilIdle()

        val saved = repo.lastSavedData()
        assertEquals(0.8f, saved.overlayOpacity, 0.001f)
        assertEquals(PICTURE, saved.imageUri)
    }

    /**
     * Scenario: a returning user is still asked.
     * Given a saved session with a picture moved by 120 px
     * When restoreSession() is called
     * Then showResumeSessionDialog is true, as today
     *
     * Clauses:
     * - a picture moved by 120 px: SessionData(imageUri, overlayOffsetX = 120f)
     * - still asked: assertEquals(true, showResumeSessionDialog)
     * Cheapest cheat: skip the question whenever a picture is saved; refused here.
     */
    @Test
    fun `a session with a moved picture still asks to resume`() = runTest(testDispatcher) {
        val repo = FakeSessionRepository()
        repo.save(SessionData(imageUri = PICTURE, overlayOffsetX = 120f))
        val viewModel = createViewModel(repo)

        viewModel.restoreSession()

        assertEquals(true, viewModel.uiState.value.showResumeSessionDialog)
    }

    /**
     * Scenario: nothing saved.
     * Given no saved session
     * When restoreSession() is called
     * Then showResumeSessionDialog is false and no picture is shown, as today
     *
     * Clauses:
     * - no saved session: a fresh fake repository, SessionData() default
     * - no question: assertEquals(false, showResumeSessionDialog)
     * - no picture: assertNull(overlayImageUri)
     * Cheapest cheat: take the empty default as "only a picture" (null equals null)
     * and apply it; it would still show nothing, so this guards the dialog staying off.
     */
    @Test
    fun `nothing saved shows no question and no picture`() = runTest(testDispatcher) {
        val repo = FakeSessionRepository()
        val viewModel = createViewModel(repo)

        viewModel.restoreSession()

        val state = viewModel.uiState.value
        assertEquals(false, state.showResumeSessionDialog)
        assertNull(state.overlayImageUri)
    }

    private companion object {
        const val PICTURE = "file:///data/picked"
    }
}

private class PickedImageFlashlightController : FlashlightController {
    override val hasFlashlight: Boolean = true
    private val _isTorchOn = MutableStateFlow(false)
    override val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()
    override fun toggleTorch() {
        _isTorchOn.value = !_isTorchOn.value
    }
}
