package com.directorx.editor.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.muxer.BufferInfo as MuxerBufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.directorx.editor.engine.segmentation.SegmentationEngine
import com.directorx.editor.model.BatchExportSourceRange
import com.directorx.editor.model.Clip
import com.directorx.editor.model.ExportConfig
import com.directorx.editor.model.Resolution
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/** Device contract for the real speed-export frame-rate cap and encoder path. */
@RunWith(AndroidJUnit4::class)
class Media3ExportRobustnessInstrumentationTest {
    @Test
    fun speedExportRemainsValidAndDoesNotAdvertiseBalloonedFrameRate() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File(context.cacheDir, "robustness-source-${System.nanoTime()}.mp4")
        val output = File(context.cacheDir, "robustness-output-${System.nanoTime()}.mp4")
        instrumentation.context.assets.open("trim-boundary.mp4").use { input ->
            source.outputStream().use(input::copyTo)
        }

        val engine = buildVideoEngine(context)
        try {
            val clip = Clip(
                sourceUri = Uri.fromFile(source),
                sourceDurationMs = 1_000L,
                timelineStartMs = 0L,
                trimStartMs = 0L,
                trimEndMs = 1_000L,
                speed = 4f,
            )
            val track = Track(type = TrackType.VIDEO, index = 0, clips = listOf(clip))
            var completed = false
            var error: Exception? = null

            runBlocking {
                withTimeout(60_000L) {
                    engine.export(
                        tracks = listOf(track),
                        config = ExportConfig(
                            resolution = Resolution.SD_480P,
                            frameRate = 30,
                        ),
                        outputFile = output,
                        onComplete = { completed = true },
                        onError = { error = it },
                    )
                }
            }

            assertNull("speed export reported an error: ${error?.message}", error)
            assertTrue("speed export did not complete", completed)
            val verification = ExportOutputVerifier.verify(
                outputFile = output,
                expectVideo = true,
                expectedDurationMs = 250L,
            )
            assertTrue("speed output failed verification: ${verification.reason}", verification.valid)

            val advertisedFrameRate = videoFrameRate(output)
            assertTrue(
                "speed output advertises a ballooned frame rate: $advertisedFrameRate",
                advertisedFrameRate == null || advertisedFrameRate <= 30.5f,
            )
        } finally {
            engine.release()
            source.delete()
            output.delete()
        }
    }

    @Test
    fun batchSourceRangeExportsOnlyTheQueuedSourceInterval() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File(context.cacheDir, "batch-cut-source-${System.nanoTime()}.mp4")
        val output = File(context.cacheDir, "batch-cut-output-${System.nanoTime()}.mp4")
        instrumentation.context.assets.open("trim-boundary.mp4").use { input ->
            source.outputStream().use(input::copyTo)
        }

        val engine = buildVideoEngine(context)
        try {
            val sourceRange = BatchExportSourceRange(
                clipId = "source-clip",
                sourceUri = Uri.fromFile(source),
                sourceDurationMs = 1_000L,
                startMs = 200L,
                endMs = 700L,
                displayName = "source-cut",
            )
            val track = Track(
                type = TrackType.VIDEO,
                index = 0,
                clips = listOf(sourceRange.toClip("batch-test-clip")),
            )
            var completed = false
            var error: Exception? = null

            runBlocking {
                withTimeout(60_000L) {
                    engine.export(
                        tracks = listOf(track),
                        config = ExportConfig(
                            resolution = Resolution.SD_480P,
                            frameRate = 30,
                        ),
                        outputFile = output,
                        onComplete = { completed = true },
                        onError = { error = it },
                    )
                }
            }

            assertNull("batch source cut reported an error: ${error?.message}", error)
            assertTrue("batch source cut did not complete", completed)
            val verification = ExportOutputVerifier.verify(
                outputFile = output,
                expectVideo = true,
                expectedDurationMs = sourceRange.durationMs,
            )
            assertTrue(
                "batch source cut failed verification: ${verification.reason}",
                verification.valid,
            )
        } finally {
            engine.release()
            source.delete()
            output.delete()
        }
    }

    @Test
    fun constantFrameRateExportNormalizesVariableInputCadence() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val vfrSource = File(context.cacheDir, "cfr-vfr-source-${System.nanoTime()}.mp4")
        val output = File(context.cacheDir, "cfr-output-${System.nanoTime()}.mp4")
        // Encode irregular presentation timestamps directly into a valid AVC
        // fixture. Remuxing the encoder output through MediaMuxer can rewrite the
        // AVC sample description as malformed MPEG-4 Visual CSD on API 35.
        createAvcFixture(vfrSource, variableFrameRate = true)
        val inputTimes = videoSampleTimes(vfrSource)
        val durationMs = videoDurationMs(vfrSource)
        assertTrue("CFR fixture must remain AVC", videoMime(vfrSource) == "video/avc")
        assertTrue("CFR fixture must contain valid AVC codec configuration", videoCodecConfigSize(vfrSource) > 1)
        assertTrue("test source did not contain an irregular cadence", inputTimes
            .zipWithNext()
            .map { (start, end) -> end - start }
            .distinct()
            .size > 1)

        val engine = buildVideoEngine(context)
        try {
            val clip = Clip(
                sourceUri = Uri.fromFile(vfrSource),
                sourceDurationMs = durationMs,
                timelineStartMs = 0L,
                trimStartMs = 0L,
                trimEndMs = durationMs,
            )
            val track = Track(type = TrackType.VIDEO, index = 0, clips = listOf(clip))
            var completed = false
            var error: Exception? = null

            runBlocking {
                withTimeout(60_000L) {
                    engine.export(
                        tracks = listOf(track),
                        config = ExportConfig(
                            resolution = Resolution.SD_480P,
                            frameRate = 30,
                            forceConstantFrameRate = true,
                        ),
                        outputFile = output,
                        onComplete = { completed = true },
                        onError = { error = it },
                    )
                }
            }

            assertNull("CFR export reported an error: ${error?.message}", error)
            assertTrue("CFR export did not complete", completed)
            val verification = ExportOutputVerifier.verify(
                outputFile = output,
                expectVideo = true,
                expectedDurationMs = durationMs,
            )
            assertTrue("CFR output failed verification: ${verification.reason}", verification.valid)

            val outputTimes = videoSampleTimes(output)
            assertTrue("CFR output did not contain enough video samples", outputTimes.size >= 2)
            val targetIntervalUs = 1_000_000L / 30L
            outputTimes.zipWithNext().forEach { (start, end) ->
                assertTrue(
                    "CFR sample interval was ${end - start}us instead of about ${targetIntervalUs}us; samples=$outputTimes",
                    abs((end - start) - targetIntervalUs) <= 2_000L,
                )
            }
            val advertisedFrameRate = videoFrameRate(output)
            assertTrue(
                "CFR output advertises an unexpected frame rate: $advertisedFrameRate",
                advertisedFrameRate == null || abs(advertisedFrameRate - 30f) <= 0.5f,
            )
        } finally {
            engine.release()
            vfrSource.delete()
            output.delete()
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createAvcFixture(output: File, variableFrameRate: Boolean = false) {
        val width = 320
        val height = 240
        val frameCount = 60
        val variableDurationsUs = longArrayOf(16_667L, 50_000L, 33_333L, 33_333L)
        var presentationTimeUs = 0L
        val codec = MediaCodec.createEncoderByType(MimeTypes.VIDEO_H264)
        val format = MediaFormat.createVideoFormat(MimeTypes.VIDEO_H264, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        var muxer: Mp4Muxer? = null
        var outputTrack = -1
        var frameIndex = 0
        var inputFinished = false
        var outputFinished = false
        val info = MediaCodec.BufferInfo()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            while (!outputFinished) {
                if (!inputFinished) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        if (frameIndex < frameCount) {
                            val image = codec.getInputImage(inputIndex)
                                ?: error("AVC encoder did not expose a flexible YUV input image")
                            try {
                                val y = image.planes[0]
                                val u = image.planes[1]
                                val v = image.planes[2]
                                for (row in 0 until height) for (column in 0 until width) {
                                    y.buffer.put(row * y.rowStride + column * y.pixelStride,
                                        (32 + (column + frameIndex * 3) % 192).toByte())
                                }
                                for (row in 0 until height / 2) for (column in 0 until width / 2) {
                                    u.buffer.put(row * u.rowStride + column * u.pixelStride, 96.toByte())
                                    v.buffer.put(row * v.rowStride + column * v.pixelStride, 160.toByte())
                                }
                            } finally {
                                image.close()
                            }
                            val framePtsUs = if (variableFrameRate) presentationTimeUs else frameIndex * 33_333L
                            codec.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, framePtsUs, 0)
                            if (variableFrameRate) {
                                presentationTimeUs += variableDurationsUs[frameIndex % variableDurationsUs.size]
                            }
                            frameIndex++
                        } else {
                            val endPtsUs = if (variableFrameRate) presentationTimeUs else frameIndex * 33_333L
                            codec.queueInputBuffer(inputIndex, 0, 0, endPtsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputFinished = true
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(muxer == null) { "AVC encoder changed output format more than once" }
                        val codecFormat = codec.outputFormat
                        val initializationData = listOf("csd-0", "csd-1").mapNotNull { key ->
                            codecFormat.getByteBuffer(key)?.duplicate()?.let { csd ->
                                ByteArray(csd.remaining()).also(csd::get)
                            }
                        }
                        check(initializationData.isNotEmpty()) {
                            "AVC encoder did not provide codec-specific initialization data"
                        }
                        val trackFormat = Format.Builder()
                            .setSampleMimeType(MimeTypes.VIDEO_H264)
                            .setWidth(width)
                            .setHeight(height)
                            .setFrameRate(30f)
                            .setInitializationData(initializationData)
                            .build()
                        val createdMuxer = requireNotNull(Mp4Muxer.Builder(FileOutputStream(output)).build()) {
                            "Unable to create AVC fixture MP4 muxer"
                        }
                        muxer = createdMuxer
                        outputTrack = createdMuxer.addTrack(trackFormat)
                    }
                    outputIndex >= 0 -> {
                        val encoded = codec.getOutputBuffer(outputIndex)
                        if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            check(outputTrack >= 0 && encoded != null) {
                                "AVC data arrived before output format"
                            }
                            val sample = java.nio.ByteBuffer.allocate(info.size)
                            encoded.position(info.offset)
                            encoded.limit(info.offset + info.size)
                            sample.put(encoded)
                            sample.flip()
                            val sampleFlags = if ((info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0) {
                                C.BUFFER_FLAG_KEY_FRAME
                            } else {
                                0
                            }
                            checkNotNull(muxer) { "AVC muxer was unavailable while writing encoded samples" }.writeSampleData(
                                outputTrack,
                                sample,
                                MuxerBufferInfo(info.presentationTimeUs, info.size, sampleFlags),
                            )
                        }
                        outputFinished = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            check(muxer != null && output.isFile && output.length() > 0L) {
                "AVC fixture was not muxed"
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { muxer?.close() }
        }
    }

    private fun videoMime(file: File): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                ?.getString(MediaFormat.KEY_MIME)
        } finally {
            extractor.release()
        }
    }

    private fun videoCodecConfigSize(file: File): Int {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val format = (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .first { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            format.getByteBuffer("csd-0")?.remaining() ?: 0
        } finally {
            extractor.release()
        }
    }

    private fun videoFrameRate(file: File): Float? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val format = (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                ?: return null
            runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                ?: runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
        } finally {
            extractor.release()
        }
    }

    private fun videoDurationMs(file: File): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val format = (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .first { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L) / 1_000L
        } finally {
            extractor.release()
        }
    }

    private fun videoSampleTimes(file: File): List<Long> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount)
                .first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            extractor.selectTrack(track)
            buildList {
                while (true) {
                    val sampleTime = extractor.sampleTime
                    if (sampleTime < 0L) break
                    add(sampleTime)
                    extractor.advance()
                }
            }.sorted()
        } finally {
            extractor.release()
        }
    }

    private fun buildVideoEngine(context: Context): VideoEngine {
        val scope = CoroutineScope(SupervisorJob())
        val segmentation = SegmentationEngine(
            context,
            ModelDownloadManager(context),
            MediaPipeUsageGate(
                consentVersionFlow = flowOf(0),
                persistConsentVersion = {},
                scope = scope,
            ),
        )
        return VideoEngine(
            context = context,
            segmentationEngine = segmentation,
            videoMattingEngine = VideoMattingEngine(context, ModelDownloadManager(context)),
            streamCopyEngine = StreamCopyExportEngine(StreamCopyMuxer(context)),
            ffmpegEngine = FFmpegEngine(context),
            fontRegistry = FontRegistry(context),
            memoryTrimRegistry = MemoryTrimRegistry(),
            productHealthLedger = ProductHealthLedger(context),
        )
    }
}
