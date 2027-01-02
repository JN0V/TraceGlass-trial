package io.github.jn0v.traceglass.feature.tracing

import android.net.Uri
import androidx.lifecycle.viewModelScope
import io.github.jn0v.traceglass.core.camera.FlashlightController
import io.github.jn0v.traceglass.core.cv.MarkerResult
import io.github.jn0v.traceglass.core.overlay.OverlayTransformCalculator
import io.github.jn0v.traceglass.core.session.SessionData
import io.github.jn0v.traceglass.core.timelapse.CompilationResult
import io.github.jn0v.traceglass.core.timelapse.SnapshotStorage
import io.github.jn0v.traceglass.core.timelapse.TimelapseCompiler
import io.github.jn0v.traceglass.feature.tracing.settings.FakeSettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class TimelapseRestoreCompileIsolationTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk()
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Uri::class)
        Dispatchers.resetMain()
    }

    private val analyzer = FrameAnalyzer(markerDetector = object : io.github.jn0v.traceglass.core.cv.MarkerDetector {
        override fun detect(
            frameBuffer: java.nio.ByteBuffer, width: Int, height: Int,
            rowStride: Int, rotation: Int
        ) = MarkerResult(emptyList(), 0L)
    })

    // The 3 snapshots left on disk by the recording being restored, marked 9 in their file name.
    private val oldFrames = listOf(
        File("/fake/restore_snap_0000_9.jpg"),
        File("/fake/restore_snap_0001_9.jpg"),
        File("/fake/restore_snap_0002_9.jpg")
    )

    // Given a saved session whose time-lapse left 3 snapshots on disk, restored and accepted,
    // so the time-lapse restore dialog is showing.
    private suspend fun restoredViewModel(
        storage: RestoreSnapshotStorage,
        compiler: RestoreRecordingCompiler,
        cacheDir: File
    ): TracingViewModel {
        val repo = FakeSessionRepository()
        repo.save(SessionData(
            imageUri = "file:///img",
            isTimelapseRecording = false,
            isTimelapsePaused = true,
            timelapseSnapshotCount = 3
        ))
        repeat(3) { storage.saveSnapshot(byteArrayOf(9), it) }
        val flashlight = object : FlashlightController {
            override val hasFlashlight: Boolean = false
            override val isTorchOn: StateFlow<Boolean> = MutableStateFlow(false)
            override fun toggleTorch() {}
        }
        val vm = TracingViewModel(
            flashlightController = flashlight,
            sessionRepository = repo,
            settingsRepository = FakeSettingsRepository(),
            transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
            frameAnalyzer = analyzer,
            timelapseOps = TimelapseOperations(
                snapshotStorage = storage,
                compiler = compiler,
                exporter = mockk(relaxed = true),
                sharer = mockk(relaxed = true),
                cacheDir = cacheDir
            ),
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher
        )
        vm.restoreSession()
        vm.onResumeSessionAccepted()
        testDispatcher.scheduler.runCurrent()
        assertEquals(3, vm.uiState.value.pendingTimelapseSnapshotCount)
        return vm
    }

    // Delivers one new camera frame (marked 1) to the callback the session armed for its capture.
    private fun takeSnapshot() {
        analyzer.snapshotCallback?.invoke(byteArrayOf(1, 2, 3))
    }

    // Given a restored time-lapse of 3 snapshots, compiled with onTimelapseRestoreCompile(),
    //   its "video ready" dialog dismissed,
    // When a new time-lapse is started, takes 1 snapshot and is stopped,
    // Then the second video is compiled from that 1 new snapshot only.
    // Clauses:
    //   - restored with 3 snapshots: storage preloaded with 3, restore dialog shows 3 (setup asserts)
    //   - compiled from the dialog: first compile call holds the 3 old frames (asserted)
    //   - dialog dismissed: showPostCompilationDialog true, then onDismissPostCompilationDialog
    //   - the second video is compiled at all: compileCalls == 2
    //   - from the 1 new snapshot only: files passed are exactly [the new frame]
    // Cheapest wrong change: clearing storage on compile before compiling would break the
    // first assertion (3 old frames); not clearing at all leaves 3 files in the second video.
    @Test
    fun `compiled after a restore then a new recording compiles only the new snapshot`() = runTest(testDispatcher) {
        val storage = RestoreSnapshotStorage()
        val compiler = RestoreRecordingCompiler()
        val cacheDir = kotlin.io.path.createTempDirectory("restore_cache").toFile()
        val vm = restoredViewModel(storage, compiler, cacheDir)

        vm.onTimelapseRestoreCompile()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(oldFrames, compiler.lastFiles)
        assertEquals(true, vm.uiState.value.showPostCompilationDialog)
        vm.onDismissPostCompilationDialog()

        vm.startTimelapse()
        testDispatcher.scheduler.runCurrent()
        takeSnapshot()
        vm.stopTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, compiler.compileCalls)
        assertEquals(listOf(File("/fake/restore_snap_0000_1.jpg")), compiler.lastFiles)
        cacheDir.deleteRecursively()
        vm.viewModelScope.cancel()
    }

    // Given a restored time-lapse of 3 snapshots, whose compilation with
    //   onTimelapseRestoreCompile() failed,
    // When a new time-lapse is started, takes 1 snapshot and is stopped,
    // Then the video is compiled from that 1 new snapshot only.
    // Clauses:
    //   - restored with 3 snapshots: setup asserts the dialog count 3
    //   - the restore compilation failed: compiler returns Error, compilationError set (asserted)
    //   - the new video is compiled: compileCalls == 2
    //   - from the 1 new snapshot only: files passed are exactly [the new frame]
    // Cheapest wrong change: clearing storage only on a successful compile leaves 3 files here.
    @Test
    fun `failed compile after a restore then a new recording compiles only the new snapshot`() = runTest(testDispatcher) {
        val storage = RestoreSnapshotStorage()
        val compiler = RestoreRecordingCompiler().apply { shouldSucceed = false }
        val cacheDir = kotlin.io.path.createTempDirectory("restore_cache").toFile()
        val vm = restoredViewModel(storage, compiler, cacheDir)

        vm.onTimelapseRestoreCompile()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(oldFrames, compiler.lastFiles)
        assertEquals("compile failed", vm.uiState.value.compilationError)
        vm.onCompilationErrorShown()

        compiler.shouldSucceed = true
        vm.startTimelapse()
        testDispatcher.scheduler.runCurrent()
        takeSnapshot()
        vm.stopTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, compiler.compileCalls)
        assertEquals(listOf(File("/fake/restore_snap_0000_1.jpg")), compiler.lastFiles)
        cacheDir.deleteRecursively()
        vm.viewModelScope.cancel()
    }

    // Kept as today.
    // Given a restored time-lapse of 3 snapshots,
    // When onTimelapseRestoreCompile() is called,
    // Then the video is compiled from the 3 snapshots.
    // Clauses:
    //   - compiled once: compileCalls == 1
    //   - from exactly the 3 restored snapshots, in order: files == oldFrames
    // Cheapest wrong change: clearing storage before reading its files gives no compile at all.
    @Test
    fun `Compile Now still compiles every restored frame`() = runTest(testDispatcher) {
        val storage = RestoreSnapshotStorage()
        val compiler = RestoreRecordingCompiler()
        val cacheDir = kotlin.io.path.createTempDirectory("restore_cache").toFile()
        val vm = restoredViewModel(storage, compiler, cacheDir)

        vm.onTimelapseRestoreCompile()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, compiler.compileCalls)
        assertEquals(oldFrames, compiler.lastFiles)
        cacheDir.deleteRecursively()
        vm.viewModelScope.cancel()
    }

    // Kept as today.
    // Given a restored, paused time-lapse of 3 snapshots, continued with onTimelapseRestoreContinue(),
    // When it is resumed, takes 1 snapshot and is stopped,
    // Then the video is compiled from the 3 old snapshots and the new one.
    // Clauses:
    //   - restored paused: SessionData paused, not recording; isTimelapsePaused after continue
    //   - resumed: resumeTimelapse()
    //   - compiled once on stop: compileCalls == 1
    //   - from the 3 old snapshots and the new one, as the 4th: files exact
    // Cheapest wrong change: clearing storage on continue or on resume drops the 3 old frames.
    @Test
    fun `a continued recording keeps its frames`() = runTest(testDispatcher) {
        val storage = RestoreSnapshotStorage()
        val compiler = RestoreRecordingCompiler()
        val cacheDir = kotlin.io.path.createTempDirectory("restore_cache").toFile()
        val vm = restoredViewModel(storage, compiler, cacheDir)

        vm.onTimelapseRestoreContinue()
        testDispatcher.scheduler.runCurrent()
        assertEquals(true, vm.uiState.value.isTimelapsePaused)

        vm.resumeTimelapse()
        testDispatcher.scheduler.runCurrent()
        takeSnapshot()
        vm.stopTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, compiler.compileCalls)
        assertEquals(oldFrames + File("/fake/restore_snap_0003_1.jpg"), compiler.lastFiles)
        cacheDir.deleteRecursively()
        vm.viewModelScope.cancel()
    }
}

// Keeps snapshots in memory; each file's name gives its index and the first byte of its frame.
private class RestoreSnapshotStorage : SnapshotStorage {
    private val files = sortedMapOf<Int, File>()

    override fun saveSnapshot(jpegData: ByteArray, index: Int): File {
        val file = File("/fake/restore_snap_%04d_%d.jpg".format(index, jpegData[0].toInt()))
        files[index] = file
        return file
    }

    override fun getSnapshotFiles(): List<File> = files.values.toList()
    override fun getSnapshotCount(): Int = files.size
    override fun clear() {
        files.clear()
    }
}

private class RestoreRecordingCompiler : TimelapseCompiler {
    var shouldSucceed = true
    var compileCalls = 0
    var lastFiles: List<File> = emptyList()

    override suspend fun compile(
        snapshotFiles: List<File>,
        outputFile: File,
        fps: Int,
        onProgress: (Float) -> Unit
    ): CompilationResult {
        compileCalls++
        lastFiles = snapshotFiles.toList()
        return if (shouldSucceed) CompilationResult.Success(outputFile)
        else CompilationResult.Error("compile failed")
    }
}
