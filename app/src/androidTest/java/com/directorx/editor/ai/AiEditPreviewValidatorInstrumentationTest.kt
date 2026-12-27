package com.directorx.editor.ai

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Project
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the real Android frame retriever and audio decoder used by AI preview
 * approval. A JVM fake cannot establish that a device can decode the selected media.
 */
@RunWith(AndroidJUnit4::class)
class AiEditPreviewValidatorInstrumentationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val workDir = File(target.cacheDir, "ai-preview-validation-${System.nanoTime()}")
    private lateinit var source: File

    @Before
    fun setUp() {
        workDir.mkdirs()
        source = File(workDir, "export-30s-av.mp4")
        instrumentation.context.assets.open("export-30s-av.mp4").use { input ->
            source.outputStream().use(input::copyTo)
        }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    @Test
    fun validatesRealLocalVideoAndAudioDecoders() {
        val sourceUri = Uri.fromFile(source)
        val sourceClip = Clip(
            id = "video-source",
            assetId = "video-source",
            sourceUri = sourceUri,
            sourceDurationMs = 30_000L,
            timelineStartMs = 0L,
            trimStartMs = 0L,
            trimEndMs = 30_000L,
        )
        val project = Project(
            id = "ai-preview-instrumentation",
            name = "AI preview decoder fixture",
            durationMs = 30_000L,
        )
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project = project,
            tracks = listOf(
                Track(
                    id = "video-track",
                    type = TrackType.VIDEO,
                    index = 0,
                    clips = listOf(sourceClip),
                ),
                Track(
                    id = "audio-track",
                    type = TrackType.AUDIO,
                    index = 1,
                    clips = listOf(sourceClip.copy(id = "audio-source", assetId = "audio-source")),
                ),
            ),
        )

        val report = AiEditPreviewValidator.validateLocalMedia(target, document)

        assertTrue("The fixture video frame must decode: ${report.warnings}", report.videoDecoded)
        assertTrue("The fixture audio track must decode: ${report.warnings}", report.audioDecoded)
        assertTrue("Clip timing must fit the project: ${report.warnings}", report.clipTimingValid)
        assertTrue("Video clips must cover the project: ${report.warnings}", report.timelineCovered)
    }
}
