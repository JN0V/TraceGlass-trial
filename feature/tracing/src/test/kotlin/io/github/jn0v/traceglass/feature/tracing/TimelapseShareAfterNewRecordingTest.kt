package io.github.jn0v.traceglass.feature.tracing

import android.net.Uri
import androidx.lifecycle.viewModelScope
import io.github.jn0v.traceglass.core.camera.FlashlightController
import io.github.jn0v.traceglass.core.cv.MarkerResult
import io.github.jn0v.traceglass.core.overlay.OverlayTransformCalculator
import io.github.jn0v.traceglass.core.timelapse.CompilationResult
import io.github.jn0v.traceglass.core.timelapse.ExportResult
import io.github.jn0v.traceglass.core.timelapse.SnapshotStorage
import io.github.jn0v.traceglass.core.timelapse.TimelapseCompiler
import io.github.jn0v.traceglass.core.timelapse.VideoExporter
import io.github.jn0v.traceglass.core.timelapse.VideoSharer
import io.github.jn0v.traceglass.feature.tracing.settings.FakeSettingsRepository
import io.mockk.mockk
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
class TimelapseShareAfterNewRecordingTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var cacheDir: File

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        cacheDir = kotlin.io.path.createTempDirectory("test_cache").toFile()
    }

    @AfterEach
    fun tearDown() {
        cacheDir.deleteRecursively()
        Dispatchers.resetMain()
    }

    private val analyzer = FrameAnalyzer(markerDetector = object : io.github.jn0v.traceglass.core.cv.MarkerDetector {
        override fun detect(
            frameBuffer: java.nio.ByteBuffer, width: Int, height: Int,
            rowStride: Int, rotation: Int
        ) = MarkerResult(emptyList(), 0L)
    })

    private val firstUri = mockk<Uri>(name = "first video")
    private val secondUri = mockk<Uri>(name = "second video")

    private fun createViewModel(exporter: SavingExporter, sharer: SharingRecorder): TracingViewModel {
        val flashlight = object : FlashlightController {
            override val hasFlashlight: Boolean = false
            override val isTorchOn: StateFlow<Boolean> = MutableStateFlow(false)
            override fun toggleTorch() {}
        }
        return TracingViewModel(
            flashlightController = flashlight,
            sessionRepository = FakeSessionRepository(),
            settingsRepository = FakeSettingsRepository(),
            transformCalculator = OverlayTransformCalculator(smoothingFactor = 1f),
            frameAnalyzer = analyzer,
            timelapseOps = TimelapseOperations(
                snapshotStorage = InMemorySnapshotStorage(),
                compiler = NumberingCompiler(),
                exporter = exporter,
                sharer = sharer,
                cacheDir = cacheDir
            ),
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher
        )
    }

    // Records a time-lapse of one snapshot, stops it and lets its video compile.
    // The compiler writes the number of the compile into the video, so the
    // first video holds byte 1 and the second byte 2.
    private fun recordAndCompile(vm: TracingViewModel) {
        vm.startTimelapse()
        testDispatcher.scheduler.runCurrent()
        analyzer.snapshotCallback?.invoke(byteArrayOf(1, 2, 3))
        vm.stopTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()
    }

    // Given a first time-lapse compiled, then saved with exportTimelapse(),
    // When a second time-lapse is recorded, stopped and compiled, and shareTimelapse() is called,
    // Then the second video is saved to the gallery, and the address shared is the second video's.
    // Clauses:
    //  - Given first saved: one export of video 1 before the second recording (asserted as setup)
    //  - the second video is saved: the exporter saw video 1 then video 2 (contents [1], [2])
    //  - the address shared is the second's: shared list is exactly [second video]
    // Cheapest wrong change: share the old address again -> shared [first video], fails.
    @Test
    fun `first saved then second shared saves and shares the second video`() = runTest(testDispatcher) {
        val exporter = SavingExporter(listOf(firstUri, secondUri))
        val sharer = SharingRecorder()
        val vm = createViewModel(exporter, sharer)

        recordAndCompile(vm)
        vm.exportTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(listOf<Byte>(1)), exporter.savedContents, "the first video is saved once")

        recordAndCompile(vm)
        vm.shareTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(listOf<Byte>(1), listOf<Byte>(2)), exporter.savedContents,
            "the second video must be saved to the gallery")
        assertEquals(listOf(secondUri), sharer.shared, "the address shared must be the second video's")
        vm.viewModelScope.cancel()
    }

    // Given a first time-lapse compiled, then shared with shareTimelapse(),
    // When a second time-lapse is recorded, stopped and compiled, and shareTimelapse() is called,
    // Then two videos were saved, and the addresses shared are the first video's, then the second's.
    // Clauses:
    //  - two videos were saved: exporter saw video 1 then video 2
    //  - addresses shared, in order: [first video, second video]
    // Cheapest wrong change: reuse the first address -> shared [first, first], fails.
    @Test
    fun `first shared then second shared saves both and shares each in turn`() = runTest(testDispatcher) {
        val exporter = SavingExporter(listOf(firstUri, secondUri))
        val sharer = SharingRecorder()
        val vm = createViewModel(exporter, sharer)

        recordAndCompile(vm)
        vm.shareTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        recordAndCompile(vm)
        vm.shareTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(listOf<Byte>(1), listOf<Byte>(2)), exporter.savedContents,
            "both videos must be saved, the first then the second")
        assertEquals(listOf(firstUri, secondUri), sharer.shared,
            "the first video's address then the second's must be shared")
        vm.viewModelScope.cancel()
    }

    // Given a time-lapse compiled, then saved with exportTimelapse(),
    // When shareTimelapse() is called, with no other time-lapse recorded,
    // Then its address is shared, and it was saved only once, as today.
    // Clauses:
    //  - its address is shared: shared list is exactly [first video]
    //  - saved only once: exporter saw only video 1, once
    // Cheapest wrong change: clear the address on every share -> saved twice, fails.
    @Test
    fun `one timelapse saved then shared is shared without saving again`() = runTest(testDispatcher) {
        val exporter = SavingExporter(listOf(firstUri, secondUri))
        val sharer = SharingRecorder()
        val vm = createViewModel(exporter, sharer)

        recordAndCompile(vm)
        vm.exportTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.shareTimelapse()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(firstUri), sharer.shared, "its address must be shared")
        assertEquals(listOf(listOf<Byte>(1)), exporter.savedContents, "it must be saved only once")
        vm.viewModelScope.cancel()
    }
}

private class InMemorySnapshotStorage : SnapshotStorage {
    private val files = sortedMapOf<Int, File>()

    override fun saveSnapshot(jpegData: ByteArray, index: Int): File {
        val file = File("/fake/snap_%04d.jpg".format(index))
        files[index] = file
        return file
    }

    override fun getSnapshotFiles(): List<File> = files.values.toList()
    override fun getSnapshotCount(): Int = files.size
    override fun clear() {
        files.clear()
    }
}

// Writes the number of each compile into the video it produces.
private class NumberingCompiler : TimelapseCompiler {
    private var compileCalls = 0

    override suspend fun compile(
        snapshotFiles: List<File>,
        outputFile: File,
        fps: Int,
        onProgress: (Float) -> Unit
    ): CompilationResult {
        compileCalls++
        outputFile.parentFile?.mkdirs()
        outputFile.writeBytes(byteArrayOf(compileCalls.toByte()))
        return CompilationResult.Success(outputFile)
    }
}

// Records the content of each video saved, and answers each save with the next address.
private class SavingExporter(private val uris: List<Uri>) : VideoExporter {
    val savedContents = mutableListOf<List<Byte>>()

    override suspend fun exportToGallery(videoFile: File, displayName: String): ExportResult {
        val uri = uris[savedContents.size]
        savedContents.add(videoFile.readBytes().toList())
        return ExportResult.Success(uri)
    }
}

private class SharingRecorder : VideoSharer {
    val shared = mutableListOf<Uri>()

    override fun shareVideo(videoUri: Uri) {
        shared.add(videoUri)
    }
}
