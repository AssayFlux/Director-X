package com.directorx.editor.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import com.directorx.editor.engine.AppLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stub engine for AI frame interpolation. See ROADMAP.md Tier A.4 and R6 / R3.
 *
 * Target: RIFE v4.6 via NCNN + Vulkan, with the zero-copy AHardwareBuffer →
 * VkImage pipeline documented in
 * https://allenkuo.medium.com/building-a-high-performance-ai-frame-interpolation-pipeline-on-android-with-vulkan-ncnn-rife-8f279cef51cd
 * (~10 FPS @ 720p, ~4 FPS @ 1080p on Snapdragon 8 Gen 3 / Adreno 750).
 *
 * ## Activation path
 *
 *   1. Self-build `librife.so` from https://github.com/nihui/rife-ncnn-vulkan
 *      with NDK r28+ so the resulting binary is 16 KB page-size aligned
 *      (R6.1 Play Store gate). Drop into `app/src/main/jniLibs/arm64-v8a/`.
 *   2. Ship the RIFE v4.6 model pair (`flownet.param` + `flownet.bin`) under
 *      `assets/models/rife/` or fetch on first use via ModelDownloadManager.
 *      Either path requires the SHA-256 column in docs/models.md §1 to be
 *      filled in before activation (R5.9b).
 *   3. Add a thin JNI bridge `RifeNative.nativeInterpolate(prev: Bitmap,
 *      next: Bitmap, timestep: Float): Bitmap` and implement [interpolatePair]
 *      against it.
 *   4. Cap tile size to 256 on devices with < 6 GB RAM to avoid the Vulkan
 *      `VK_ERROR_OUT_OF_DEVICE_MEMORY` crash documented in
 *      https://github.com/nihui/rife-ncnn-vulkan/issues.
 *   5. Use one worker thread for inference — Adreno 750 has a single compute
 *      queue and additional workers don't increase throughput.
 *
 * ## License
 *
 * The NCNN/Vulkan implementation source is MIT, but that does not
 * establish redistribution rights for the separate RIFE checkpoint files.
 * The exact v4.6 model pair, source revision, notices, byte sizes, and SHA-256
 * values must be reviewed and pinned independently. Do not bundle, download,
 * or activate model weights until those terms are approved.
 */
enum class FrameInterpolationModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

@Singleton
class FrameInterpolationEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager,
    private val ffmpegEngine: FFmpegEngine
) {
    companion object {
        private const val TAG = "FrameInterpEngine"
        const val TARGET_MODEL_FAMILY = "rife"
        const val TARGET_MODEL_VERSION = "4.9"
        const val TARGET_MODEL_FOOTPRINT_BYTES = 22_500_000L
        const val TARGET_MODEL_FILENAME = "rife49.onnx"
        private const val MODEL_MIN_BYTES = 21_000_000L
        private const val MODEL_URL = "https://huggingface.co/edgetools/rife/resolve/18dcfbe2c349d5922e353708153581d2039c576c/rife49.onnx"
        private const val MODEL_SHA256 = "76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f"
        /** Devices with less than this RAM should run with reduced tile size (256). */
        const val LOW_VRAM_RAM_MB = 6_144
    }

    /**
     * Configuration for slow-motion frame interpolation.
     *
     * @param multiplier How many intermediate frames to generate between each pair.
     *   2x = 1 intermediate frame (doubles frame count), 4x = 3, 8x = 7.
     * @param quality Preview mode uses lower resolution for speed; Export uses full resolution.
     * @param resolutionCap Maximum resolution to process. Frames above this are downscaled
     *   before interpolation and upscaled after. Reduces VRAM usage and inference time.
     */
    data class SlowMotionConfig(
        val multiplier: Int = 2,
        val quality: Quality = Quality.PREVIEW,
        val resolutionCap: Int = 720
    ) {
        init {
            require(multiplier in setOf(2, 4, 8)) { "Multiplier must be 2, 4, or 8" }
        }

        enum class Quality {
            /** Lower resolution, faster processing. Good for timeline preview. */
            PREVIEW,
            /** Full resolution, slower processing. Used for final export. */
            EXPORT
        }
    }

    /**
     * Result of a frame interpolation operation.
     *
     * @param outputUri URI to the generated slow-motion video
     * @param originalFrameCount Number of frames in the source video
     * @param interpolatedFrameCount Total frames in the output (original + generated)
     * @param processingTimeMs Total wall-clock time for the operation
     * @param usedMlModel True if RIFE was used; false if frame duplication fallback was used
     */
    data class InterpolationResult(
        val outputUri: Uri,
        val originalFrameCount: Int,
        val interpolatedFrameCount: Int,
        val processingTimeMs: Long,
        val usedMlModel: Boolean
    )

    private val modelFile = File(context.filesDir, "models/rife/$TARGET_MODEL_FILENAME")
    private val _modelState = MutableStateFlow(if (isModelReady()) FrameInterpolationModelState.READY else FrameInterpolationModelState.NOT_DOWNLOADED)
    val modelState: StateFlow<FrameInterpolationModelState> = _modelState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()
    @Volatile private var cachedSession: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var verifiedModelLength: Long = -1L
    @Volatile private var verifiedModelModified: Long = -1L

    /** Hash the model once per immutable on-disk version, not once per generated frame. */
    @Synchronized
    private fun hasVerifiedModel(): Boolean {
        if (!modelFile.isFile) return false
        val length = modelFile.length()
        val modified = modelFile.lastModified()
        if (length == verifiedModelLength && modified == verifiedModelModified) return true
        val verified = ModelDownloadManager.verifyChecksumOrDelete(modelFile, MODEL_MIN_BYTES, MODEL_SHA256)
        if (verified) {
            verifiedModelLength = modelFile.length()
            verifiedModelModified = modelFile.lastModified()
        } else {
            verifiedModelLength = -1L
            verifiedModelModified = -1L
        }
        return verified
    }

    fun isModelReady(): Boolean = hasVerifiedModel()

    /**
     * Download the RIFE v4.6 NCNN model to device storage.
     *
     * @param onProgress Progress callback in [0.0, 1.0]
     */
    suspend fun downloadModel(
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        _modelState.value = FrameInterpolationModelState.DOWNLOADING
        _downloadProgress.value = 0f
        try {
            modelFile.parentFile?.mkdirs()
            if (!hasVerifiedModel()) modelDownloadManager.downloadFiles(
                files = listOf(ModelDownloadManager.ModelFile(
                    url = MODEL_URL, targetFile = modelFile, minimumBytes = MODEL_MIN_BYTES,
                    estimatedBytes = TARGET_MODEL_FOOTPRINT_BYTES, maxBytes = TARGET_MODEL_FOOTPRINT_BYTES,
                    displayName = "RIFE 4.9 frame interpolation", sha256 = MODEL_SHA256, checksumRequired = true
                )), totalEstimateBytes = TARGET_MODEL_FOOTPRINT_BYTES,
                wifiOnly = wifiOnly,
                onProgress = { p -> _downloadProgress.value = p.coerceIn(0f, 1f); onProgress(_downloadProgress.value) }
            )
            val ready = hasVerifiedModel()
            _modelState.value = if (ready) FrameInterpolationModelState.READY else FrameInterpolationModelState.ERROR
            if (ready) { _downloadProgress.value = 1f; onProgress(1f) }
            ready
        } catch (cancelled: CancellationException) {
            _modelState.value = if (hasVerifiedModel()) FrameInterpolationModelState.READY else FrameInterpolationModelState.NOT_DOWNLOADED
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "RIFE model download failed", failure)
            _modelState.value = if (hasVerifiedModel()) FrameInterpolationModelState.READY else FrameInterpolationModelState.ERROR
            false
        }
    }

    /**
     * Generate intermediate frames between each pair of frames in the input video
     * to produce a slow-motion output.
     *
     * @param inputUri Source video URI
     * @param outputUri Destination URI for the interpolated video
     * @param config Slow-motion configuration (multiplier, quality, resolution cap)
     * @param onProgress Progress callback in [0.0, 1.0]
     * @return InterpolationResult with output details, or null on failure
     */
    suspend fun interpolateFrames(
        inputUri: Uri,
        outputUri: Uri,
        config: SlowMotionConfig = SlowMotionConfig(),
        onProgress: (Float) -> Unit = {}
    ): InterpolationResult? = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        if (!hasVerifiedModel()) {
            AppLog.w(TAG, "RIFE model is not downloaded or failed checksum verification")
            return@withContext null
        }
        val outputFpsLimit = 120
        val retriever = android.media.MediaMetadataRetriever()
        var tempDir: File? = null
        var outputFile: File? = null
        try {
            retriever.setDataSource(context, inputUri)
            val durationMs = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: return@withContext null
            val sourceWidth = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: return@withContext null
            val sourceHeight = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: return@withContext null
            val sourceFps = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
            )?.toFloatOrNull()?.takeIf { it.isFinite() && it in 1f..120f } ?: 30f
            val fps = sourceFps.roundToInt().coerceIn(1, 120)
            val outputFps = fps * config.multiplier
            if (durationMs <= 0L || sourceWidth <= 0 || sourceHeight <= 0 ||
                outputFps > outputFpsLimit || sourceWidth.toLong() * sourceHeight > 16_000_000L
            ) {
                AppLog.w(TAG, "RIFE export dimensions, duration, or output frame rate exceed supported limits")
                return@withContext null
            }

            val intervalUs = (1_000_000.0 / sourceFps).toLong().coerceAtLeast(1L)
            val durationUs = durationMs * 1_000L
            val totalFrames = ((durationUs / intervalUs) + 1L).coerceIn(2L, 9_000L).toInt()
            val target = outputUri.path?.let(::File) ?: return@withContext null
            outputFile = target
            target.parentFile?.mkdirs()
            target.delete()
            val workspace = File(context.cacheDir, "rife-frames-${System.currentTimeMillis()}")
            check(workspace.mkdirs()) { "Could not create RIFE frame workspace" }
            tempDir = workspace

            val estimatedFrames = durationUs / intervalUs + 1L
            if (estimatedFrames !in 2L..9_000L) {
                AppLog.w(TAG, "RIFE export exceeds the 9,000-frame processing limit")
                return@withContext null
            }
            val totalFrames = estimatedFrames.toInt()
            val processingCap = if (config.quality == SlowMotionConfig.Quality.PREVIEW) {
                config.resolutionCap.coerceIn(256, 2160)
            } else {
                1920 // Bound export inference memory; generated frames are scaled back to source size.
            }
            val framePattern = File(workspace, "frame_%05d.png")
            var previousProcessed: Bitmap? = null
            var writtenFrames = 0
            var generatedFrames = 0
            var expectedWidth = 0
            var expectedHeight = 0
            try {
                for (index in 0 until totalFrames) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val timeUs = (index.toLong() * intervalUs).coerceAtMost(durationUs)
                    val current = retriever.getFrameAtTime(
                        timeUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST
                    ) ?: error("Could not decode source frame $index")
                    var processed: Bitmap? = null
                    try {
                        if (index == 0) {
                            expectedWidth = current.width
                            expectedHeight = current.height
                        } else {
                            check(current.width == expectedWidth && current.height == expectedHeight) {
                                "Source video changed frame dimensions during interpolation"
                            }
                        }
                        val scale = minOf(1f, processingCap.toFloat() / maxOf(current.width, current.height))
                        val processWidth = (current.width * scale).roundToInt().coerceAtLeast(32)
                        val processHeight = (current.height * scale).roundToInt().coerceAtLeast(32)
                        processed = if (processWidth != current.width || processHeight != current.height) {
                            Bitmap.createScaledBitmap(current, processWidth, processHeight, true)
                        } else current

                        val prior = previousProcessed
                        if (prior == null) {
                            File(workspace, "frame_%05d.png".format(writtenFrames++)).outputStream().use { stream ->
                                check(current.compress(Bitmap.CompressFormat.PNG, 100, stream))
                            }
                        } else {
                            for (step in 1 until config.multiplier) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                val small = interpolatePair(
                                    prior, processed,
                                    step.toFloat() / config.multiplier
                                ) ?: error("RIFE inference failed for frame pair $index")
                                val output = if (small.width != current.width || small.height != current.height) {
                                    Bitmap.createScaledBitmap(small, current.width, current.height, true)
                                } else small
                                try {
                                    File(workspace, "frame_%05d.png".format(writtenFrames++)).outputStream().use { stream ->
                                        check(output.compress(Bitmap.CompressFormat.PNG, 100, stream))
                                    }
                                } finally {
                                    if (output !== small) output.recycle()
                                    small.recycle()
                                }
                                generatedFrames++
                            }
                            File(workspace, "frame_%05d.png".format(writtenFrames++)).outputStream().use { stream ->
                                check(current.compress(Bitmap.CompressFormat.PNG, 100, stream))
                            }
                        }
                        previousProcessed?.recycle()
                        previousProcessed = Bitmap.createBitmap(processed)
                    } finally {
                        if (processed != null && processed !== current) processed.recycle()
                        current.recycle()
                    }
                    onProgress((index + 1).toFloat() / totalFrames * 0.9f)
                }
            } finally {
                previousProcessed?.recycle()
            }

            val encoded = ffmpegEngine.encodeImageSequenceWithAudio(
                inputUri = inputUri,
                framePattern = framePattern.absolutePath,
                fps = outputFps,
                outputFile = target,
                onProgress = { progress -> onProgress(0.9f + progress.coerceIn(0f, 1f) * 0.1f) }
            )
            if (!encoded || !target.isFile || target.length() <= 0L) {
                target.delete()
                return@withContext null
            }
            onProgress(1f)
            InterpolationResult(
                outputUri = outputUri,
                originalFrameCount = totalFrames,
                interpolatedFrameCount = generatedFrames,
                processingTimeMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                usedMlModel = true
            )
        } catch (cancelled: CancellationException) {
            outputFile?.delete()
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "RIFE video interpolation failed", failure)
            outputFile?.delete()
            null
        } finally {
            runCatching { retriever.release() }
            tempDir?.deleteRecursively()
        }
    }

    /**
     * Interpolate a single pair of frames, returning the intermediate bitmap.
     * Useful for preview/thumbnail generation.
     *
     * @param frame1 First frame bitmap
     * @param frame2 Second frame bitmap
     * @param timestep Position between frames in [0.0, 1.0] (0.5 = midpoint)
     * @return Interpolated bitmap, or null if model is not ready
     */
    suspend fun interpolatePair(
        frame1: Bitmap,
        frame2: Bitmap,
        timestep: Float = 0.5f
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (frame1.isRecycled || frame2.isRecycled || frame1.width != frame2.width ||
            frame1.height != frame2.height || !timestep.isFinite() || timestep !in 0f..1f ||
            frame1.byteCount.toLong() + frame2.byteCount.toLong() > NativeProcessingPolicy.MAX_IMAGE_INPUT_BYTES ||
            !hasVerifiedModel()
        ) return@withContext null
        var firstTensor: OnnxTensor? = null
        var secondTensor: OnnxTensor? = null
        var timeTensor: OnnxTensor? = null
        var result: ai.onnxruntime.OrtSession.Result? = null
        try {
            val width = ((frame1.width + 31) / 32) * 32
            val height = ((frame1.height + 31) / 32) * 32
            val session = synchronized(this@FrameInterpolationEngine) {
                cachedSession?.session ?: OnnxSessionFactory.createSession(OrtEnvironment.getEnvironment(), modelFile.absolutePath)
                    .also { cachedSession = it }.session
            }
            fun tensorFor(bitmap: Bitmap): OnnxTensor {
                val source = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(source, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val values = FloatArray(3 * width * height)
                for (y in 0 until height) for (x in 0 until width) {
                    val color = source[y.coerceAtMost(bitmap.height - 1) * bitmap.width + x.coerceAtMost(bitmap.width - 1)]
                    val i = y * width + x
                    values[i] = ((color ushr 16) and 255) / 255f
                    values[width * height + i] = ((color ushr 8) and 255) / 255f
                    values[2 * width * height + i] = (color and 255) / 255f
                }
                return OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), FloatBuffer.wrap(values),
                    longArrayOf(1, 3, height.toLong(), width.toLong()))
            }
            firstTensor = tensorFor(frame1)
            secondTensor = tensorFor(frame2)
            timeTensor = OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), FloatBuffer.wrap(floatArrayOf(timestep)), longArrayOf(1))
            result = session.run(mapOf("img0" to firstTensor!!, "img1" to secondTensor!!, "timestep" to timeTensor!!))
            @Suppress("UNCHECKED_CAST")
            val planes = (result!![0].value as Array<Array<Array<FloatArray>>>)[0]
            require(planes.size == 3 && planes.all { it.size == height && it.all { row -> row.size == width } }) {
                "Unexpected RIFE output tensor shape"
            }
            val pixels = IntArray(frame1.width * frame1.height)
            for (y in 0 until frame1.height) for (x in 0 until frame1.width) {
                val red = (planes[0][y][x] * 255f).toInt().coerceIn(0, 255)
                val green = (planes[1][y][x] * 255f).toInt().coerceIn(0, 255)
                val blue = (planes[2][y][x] * 255f).toInt().coerceIn(0, 255)
                pixels[y * frame1.width + x] = (0xff shl 24) or (red shl 16) or (green shl 8) or blue
            }
            Bitmap.createBitmap(pixels, frame1.width, frame1.height, Bitmap.Config.ARGB_8888)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "RIFE frame interpolation failed", failure)
            null
        } finally {
            result?.close(); firstTensor?.close(); secondTensor?.close(); timeTensor?.close()
        }
    }

    @Synchronized fun release() { cachedSession?.close(); cachedSession = null }
    fun deleteModel(): Boolean {
        release()
        val removed = modelDownloadManager.removeModel(modelFile)
        _modelState.value = FrameInterpolationModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return removed
    }
}
