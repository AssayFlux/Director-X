package com.directorx.editor.engine

import kotlin.math.roundToInt
import java.nio.FloatBuffer
import java.io.File
import kotlinx.coroutines.CancellationException
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.directorx.editor.engine.AppLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stub engine for AI style transfer. See ROADMAP.md Tier A.11.
 *
 * Targets two model families:
 *  - **AnimeGANv2** for cartoon / anime stylization
 *    (https://github.com/TachibanaYoshino/AnimeGANv2). ~9 MB per variant.
 *  - **Fast Neural Style Transfer** (Johnson 2016) for painterly transfers
 *    (https://github.com/yakhyo/fast-neural-style-transfer). 6-7 MB per style.
 *
 * Both run through the ONNX Runtime that already ships with ClearCut. Each
 * style is an opt-in download via `ModelDownloadManager`; users tap a style
 * card → "Download ~9 MB?" sheet → model is fetched and the engine is
 * activated for that style only.
 *
 * ## Activation path
 *
 *   1. Host each model on a stable URL (or use the upstream Hugging Face
 *      mirrors); record SHA-256 in [docs/models.md](../../../../../../docs/models.md) §1.
 *   2. Wire `prepareStyle(StylePreset)` to download via
 *      `ModelDownloadManager`, with the size cost surfaced to the user
 *      ahead of the download.
 *   3. Implement [stylizeBitmap] with `OrtSession.run(...)` — input tensor
 *      `image` (NCHW, BGR normalized to model-specific mean / std), read
 *      back the stylized tensor, denormalize.
 *   4. AnimeGAN expects 256×256 fixed input; tile-and-blend for larger
 *      frames, identical pattern to InpaintingEngine.
 *   5. Add a clip-level "Style Transfer" effect entry so the export pipeline
 *      reuses the same ONNX session across frames in a clip range.
 *
 * ## License
 *
 * - AnimeGANv2 upstream terms restrict use to non-commercial purposes
 *   unless separate written authorization is obtained. Do not ship it in a
 *   commercial build without documented approval; weight terms are separate.
 * - Fast Neural Style Transfer implementation source: MIT. Each individual
 *   weight file still needs its own provenance, license, and SHA-256 review.
 */
@Singleton
class StyleTransferEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager,
    private val ffmpegEngine: FFmpegEngine
) {
    companion object {
        private const val TAG = "StyleTransferEngine"
        const val TARGET_ANIMEGAN_SOURCE_URL = "https://github.com/TachibanaYoshino/AnimeGANv2"
        const val TARGET_FAST_NST_SOURCE_URL = "https://github.com/yakhyo/fast-neural-style-transfer"
        const val ANIMEGAN_INPUT_SIZE_PX = 256
        const val FAST_NST_INPUT_SIZE_PX = 480
        private const val UDNIE_MODEL_URL = "https://huggingface.co/onnxmodelzoo/udnie-9/resolve/ab74109f694dc8117f5e39a8571ac53bf83618f6/udnie-9.onnx"
        private const val UDNIE_MODEL_SHA256 = "8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d"
        private const val UDNIE_MODEL_BYTES = 6_728_029L
        private const val MAX_STYLE_INPUT_DIMENSION = 1280
    }

    /**
     * Available style presets with their associated model information.
     *
     * @param displayName Human-readable name for UI
     * @param modelFilename ONNX model filename
     * @param modelSizeBytes Approximate model size for download progress
     * @param family Which model family this style belongs to
     * @param description Brief description of the visual effect
     */
    enum class StylePreset(
        val displayName: String,
        val modelFilename: String,
        val modelSizeBytes: Long,
        val family: ModelFamily,
        val description: String
    ) {
        /** Hayao Miyazaki (Studio Ghibli) anime style. Soft colors, painterly. */
        ANIME_HAYAO(
            "Anime (Hayao)", "animegan2_hayao.onnx", 8_600_000L,
            ModelFamily.ANIME_GAN, "Studio Ghibli-inspired anime style"
        ),
        /** Makoto Shinkai (Your Name) anime style. Vivid skies, saturated colors. */
        ANIME_SHINKAI(
            "Anime (Shinkai)", "animegan2_shinkai.onnx", 8_600_000L,
            ModelFamily.ANIME_GAN, "Vivid colors, dramatic skies"
        ),
        /** Satoshi Kon (Paprika) anime style. Surreal, detailed. */
        ANIME_PAPRIKA(
            "Anime (Paprika)", "animegan2_paprika.onnx", 8_600_000L,
            ModelFamily.ANIME_GAN, "Surreal, detailed animation style"
        ),
        /** Roman mosaic tile pattern. */
        MOSAIC(
            "Mosaic", "fast_nst_mosaic.onnx", 6_500_000L,
            ModelFamily.FAST_NST, "Roman mosaic tile pattern"
        ),
        /** Van Gogh's Starry Night painting style. */
        STARRY_NIGHT(
            "Starry Night", "fast_nst_starry_night.onnx", 6_500_000L,
            ModelFamily.FAST_NST, "Van Gogh swirling brushstrokes"
        ),
        /** Candy — bright, colorful abstract. */
        CANDY(
            "Candy", "fast_nst_candy.onnx", 6_500_000L,
            ModelFamily.FAST_NST, "Bright, colorful abstract style"
        ),
        /** Udnie — cubist abstract (Francis Picabia). */
        UDNIE(
            "Udnie", "udnie-9.onnx", UDNIE_MODEL_BYTES,
            ModelFamily.FAST_NST, "Cubist abstract art style"
        ),
        /** Rain Princess — impressionist rain scene. */
        RAIN_PRINCESS(
            "Rain Princess", "fast_nst_rain_princess.onnx", 6_500_000L,
            ModelFamily.FAST_NST, "Impressionist rain scene style"
        ),
        /** Pencil sketch effect. No ML model required — uses edge detection. */
        PENCIL_SKETCH(
            "Pencil Sketch", "", 0L,
            ModelFamily.OPENCV, "Black and white pencil sketch"
        );

        /** Whether this style requires a downloaded ML model. */
        val requiresModel: Boolean get() = modelSizeBytes > 0
    }

    enum class ModelFamily {
        /** AnimeGANv2 models. Input: [0,1], Output: [-1,1]. */
        ANIME_GAN,
        /** Fast Neural Style Transfer models. Input: [0,255], Output: [0,255]. */
        FAST_NST,
        /** OpenCV-based effects (no ML model needed). */
        OPENCV
    }

    /**
     * Result of applying a style to a single frame.
     *
     * @param outputBitmap The stylized frame
     * @param style Which style was applied
     * @param processingTimeMs Inference time in milliseconds
     */
    data class StyleResult(
        val outputBitmap: Bitmap,
        val style: StylePreset,
        val processingTimeMs: Long
    )

    /**
     * Result of applying a style to an entire video.
     *
     * @param outputUri URI to the stylized video
     * @param style Which style was applied
     * @param framesProcessed Total frames processed
     * @param totalProcessingTimeMs Wall-clock time
     * @param averageFps Average processing speed
     */
    data class VideoStyleResult(
        val outputUri: Uri,
        val style: StylePreset,
        val framesProcessed: Int,
        val totalProcessingTimeMs: Long,
        val averageFps: Float
    )

    private val udnieModelFile = File(context.filesDir, "models/style-transfer/${StylePreset.UDNIE.modelFilename}")
    @Volatile private var cachedStyleSession: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var verifiedUdnieLength: Long = -1L
    @Volatile private var verifiedUdnieModified: Long = -1L
    private val _modelState = kotlinx.coroutines.flow.MutableStateFlow(
        if (isStyleReady(StylePreset.UDNIE)) StyleModelState.READY else StyleModelState.NOT_DOWNLOADED
    )
    val modelState: kotlinx.coroutines.flow.StateFlow<StyleModelState> = _modelState
    private val _downloadProgress = kotlinx.coroutines.flow.MutableStateFlow(0f)
    val downloadProgress: kotlinx.coroutines.flow.StateFlow<Float> = _downloadProgress.asStateFlow()

    enum class StyleModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

    @Synchronized
    private fun hasVerifiedUdnieModel(): Boolean {
        if (!udnieModelFile.isFile) return false
        val length = udnieModelFile.length()
        val modified = udnieModelFile.lastModified()
        if (length == verifiedUdnieLength && modified == verifiedUdnieModified) return true
        val verified = ModelDownloadManager.verifyChecksumOrDelete(
            udnieModelFile, UDNIE_MODEL_BYTES, UDNIE_MODEL_SHA256
        )
        if (verified) {
            verifiedUdnieLength = udnieModelFile.length()
            verifiedUdnieModified = udnieModelFile.lastModified()
        } else {
            verifiedUdnieLength = -1L
            verifiedUdnieModified = -1L
        }
        return verified
    }

    /** Whether a given style's model is downloaded and ready. */
    fun isStyleReady(style: StylePreset): Boolean = when (style) {
        StylePreset.PENCIL_SKETCH -> true
        StylePreset.UDNIE -> hasVerifiedUdnieModel()
        else -> false
    }

    /** Get list of all styles that are ready to use (downloaded or model-free). */
    fun getAvailableStyles(): List<StylePreset> {
        return StylePreset.entries.filter { isStyleReady(it) }
    }

    /** Get list of all styles that need to be downloaded. */
    fun getDownloadableStyles(): List<StylePreset> {
        return StylePreset.entries.filter { it.requiresModel && !isStyleReady(it) }
    }

    /**
     * Download the model for a specific style preset.
     *
     * @param style Which style to download
     * @param onProgress Progress callback in [0.0, 1.0]
     */
    suspend fun downloadStyle(
        style: StylePreset,
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        if (!style.requiresModel) return@withContext true
        if (style != StylePreset.UDNIE) return@withContext false
        _modelState.value = StyleModelState.DOWNLOADING
        _downloadProgress.value = 0f
        try {
            udnieModelFile.parentFile?.mkdirs()
            if (!hasVerifiedUdnieModel()) {
                modelDownloadManager.downloadFiles(
                    files = listOf(
                        ModelDownloadManager.ModelFile(
                            url = UDNIE_MODEL_URL,
                            targetFile = udnieModelFile,
                            minimumBytes = UDNIE_MODEL_BYTES,
                            estimatedBytes = UDNIE_MODEL_BYTES,
                            maxBytes = UDNIE_MODEL_BYTES,
                            displayName = "Fast Neural Style Transfer — Udnie",
                            sha256 = UDNIE_MODEL_SHA256,
                            checksumRequired = true
                        )
                    ),
                    totalEstimateBytes = UDNIE_MODEL_BYTES,
                    wifiOnly = wifiOnly,
                    onProgress = { progress ->
                        _downloadProgress.value = progress.coerceIn(0f, 1f)
                        onProgress(_downloadProgress.value)
                    }
                )
            }
            val ready = hasVerifiedUdnieModel()
            _modelState.value = if (ready) StyleModelState.READY else StyleModelState.ERROR
            if (ready) {
                _downloadProgress.value = 1f
                onProgress(1f)
            }
            ready
        } catch (cancelled: CancellationException) {
            _modelState.value = if (hasVerifiedUdnieModel()) StyleModelState.READY else StyleModelState.NOT_DOWNLOADED
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Udnie style model download failed", failure)
            _modelState.value = if (hasVerifiedUdnieModel()) StyleModelState.READY else StyleModelState.ERROR
            false
        }
    }

    /**
     * Apply an artistic style to a single frame.
     *
     * @param bitmap Input frame
     * @param style Which style preset to apply
     * @param onProgress Progress callback in [0.0, 1.0]
     * @return StyleResult with the stylized bitmap, or null on failure
     */
    suspend fun applyStyle(
        bitmap: Bitmap,
        style: StylePreset,
        onProgress: (Float) -> Unit = {}
    ): StyleResult? = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return@withContext null
        if (bitmap.byteCount.toLong() > NativeProcessingPolicy.MAX_IMAGE_INPUT_BYTES) {
            AppLog.w(TAG, "applyStyle: input bitmap exceeds native processing limit")
            return@withContext null
        }
        val startedAt = System.currentTimeMillis()
        try {
            if (style == StylePreset.PENCIL_SKETCH) {
                val pixels = IntArray(Math.multiplyExact(bitmap.width, bitmap.height))
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val output = renderPencilSketchPixels(pixels, bitmap.width, bitmap.height)
                onProgress(0.9f)
                val rendered = Bitmap.createBitmap(output, bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                onProgress(1f)
                return@withContext StyleResult(rendered, style, (System.currentTimeMillis() - startedAt).coerceAtLeast(0L))
            }
            if (style != StylePreset.UDNIE || !hasVerifiedUdnieModel()) return@withContext null

            val scale = minOf(1f, MAX_STYLE_INPUT_DIMENSION.toFloat() / maxOf(bitmap.width, bitmap.height))
            val input = if (scale < 1f) Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            ) else bitmap
            var tensor: OnnxTensor? = null
            var result: ai.onnxruntime.OrtSession.Result? = null
            try {
                val width = input.width
                val height = input.height
                val source = IntArray(Math.multiplyExact(width, height))
                input.getPixels(source, 0, width, 0, 0, width, height)
                val values = FloatArray(Math.multiplyExact(3, source.size))
                val planeSize = source.size
                for (index in source.indices) {
                    val color = source[index]
                    values[index] = ((color ushr 16) and 255).toFloat()
                    values[planeSize + index] = ((color ushr 8) and 255).toFloat()
                    values[2 * planeSize + index] = (color and 255).toFloat()
                }
                val session = synchronized(this@StyleTransferEngine) {
                    cachedStyleSession?.session ?: OnnxSessionFactory.createSession(
                        OrtEnvironment.getEnvironment(), udnieModelFile.absolutePath
                    ).also { cachedStyleSession = it }.session
                }
                tensor = OnnxTensor.createTensor(
                    OrtEnvironment.getEnvironment(), FloatBuffer.wrap(values),
                    longArrayOf(1, 3, height.toLong(), width.toLong())
                )
                result = session.run(mapOf(session.inputNames.first() to tensor!!))
                @Suppress("UNCHECKED_CAST")
                val planes = (result!![session.outputNames.first()].value as Array<Array<Array<FloatArray>>>)[0]
                require(planes.size == 3 && planes.all { it.size == height && it.all { row -> row.size == width } }) {
                    "Unexpected Fast NST output tensor shape"
                }
                val outputPixels = IntArray(source.size)
                for (y in 0 until height) for (x in 0 until width) {
                    val index = y * width + x
                    val red = planes[0][y][x].coerceIn(0f, 255f).toInt()
                    val green = planes[1][y][x].coerceIn(0f, 255f).toInt()
                    val blue = planes[2][y][x].coerceIn(0f, 255f).toInt()
                    outputPixels[index] = (0xff shl 24) or (red shl 16) or (green shl 8) or blue
                }
                onProgress(0.9f)
                val processed = Bitmap.createBitmap(outputPixels, width, height, Bitmap.Config.ARGB_8888)
                val outputBitmap = if (processed.width != bitmap.width || processed.height != bitmap.height) {
                    Bitmap.createScaledBitmap(processed, bitmap.width, bitmap.height, true).also { processed.recycle() }
                } else processed
                onProgress(1f)
                StyleResult(outputBitmap, style, (System.currentTimeMillis() - startedAt).coerceAtLeast(0L))
            } finally {
                result?.close()
                tensor?.close()
                if (input !== bitmap) input.recycle()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Neural style transfer failed", failure)
            null
        }
    }


    /**
     * Apply an artistic style to an entire video.
     *
     * @param uri Source video URI
     * @param style Which style preset to apply
     * @param outputUri Destination URI for the stylized video
     * @param onProgress Progress callback in [0.0, 1.0]
     * @return VideoStyleResult, or null on failure
     */
    suspend fun applyStyleToVideo(
        uri: Uri,
        style: StylePreset,
        outputUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): VideoStyleResult? = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        if (!isStyleReady(style)) return@withContext null
        val retriever = android.media.MediaMetadataRetriever()
        var workspace: File? = null
        var destination: File? = null
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: return@withContext null
            val width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: return@withContext null
            val height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: return@withContext null
            val fpsValue = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()?.takeIf { it.isFinite() && it in 1f..120f } ?: 30f
            val fps = fpsValue.roundToInt().coerceIn(1, 120)
            if (durationMs <= 0L || width <= 0 || height <= 0 || width.toLong() * height > 40_000_000L) {
                return@withContext null
            }
            val intervalUs = (1_000_000.0 / fpsValue).toLong().coerceAtLeast(1L)
            val durationUs = durationMs * 1_000L
            val estimatedFrames = durationUs / intervalUs + 1L
            if (estimatedFrames !in 1L..9_000L) {
                AppLog.w(TAG, "Style-transfer export exceeds the 9,000-frame processing limit")
                return@withContext null
            }
            val totalFrames = estimatedFrames.toInt()
            val target = outputUri.path?.let(::File) ?: return@withContext null
            destination = target
            target.parentFile?.mkdirs()
            target.delete()
            val frameDir = File(context.cacheDir, "style-frames-${System.currentTimeMillis()}")
            check(frameDir.mkdirs()) { "Could not create style-transfer workspace" }
            workspace = frameDir
            for (index in 0 until totalFrames) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val frame = retriever.getFrameAtTime(
                    (index.toLong() * intervalUs).coerceAtMost(durationUs),
                    android.media.MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: error("Could not decode style-transfer frame $index")
                try {
                    val styled = applyStyle(frame, style) { progress ->
                        onProgress(((index + progress) / totalFrames.toFloat()) * 0.9f)
                    } ?: error("Style inference failed for frame $index")
                    try {
                        File(frameDir, "frame_%05d.png".format(index)).outputStream().use { stream ->
                            check(styled.outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                        }
                    } finally {
                        styled.outputBitmap.recycle()
                    }
                } finally {
                    frame.recycle()
                }
            }
            val encoded = ffmpegEngine.encodeImageSequenceWithAudio(
                inputUri = uri,
                framePattern = File(frameDir, "frame_%05d.png").absolutePath,
                fps = fps,
                outputFile = target,
                onProgress = { progress -> onProgress(0.9f + progress.coerceIn(0f, 1f) * 0.1f) }
            )
            if (!encoded || !target.isFile || target.length() <= 0L) {
                target.delete()
                return@withContext null
            }
            onProgress(1f)
            VideoStyleResult(
                outputUri = outputUri,
                style = style,
                framesProcessed = totalFrames,
                totalProcessingTimeMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                averageFps = totalFrames / ((System.currentTimeMillis() - startedAt).coerceAtLeast(1L) / 1000f)
            )
        } catch (cancelled: CancellationException) {
            destination?.delete()
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Style-transfer video processing failed", failure)
            destination?.delete()
            null
        } finally {
            runCatching { retriever.release() }
            workspace?.deleteRecursively()
        }
    }

    @Synchronized
    fun release() {
        cachedStyleSession?.close()
        cachedStyleSession = null
    }

    fun deleteStyleModel(): Boolean {
        release()
        val deleted = modelDownloadManager.removeModel(udnieModelFile)
        verifiedUdnieLength = -1L
        verifiedUdnieModified = -1L
        _modelState.value = StyleModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return deleted
    }
}

/**
 * Deterministic, model-free pencil rendering. Sobel luminance gradients form
 * graphite strokes; low-frequency luminance is retained as paper shading.
 * Kept pure so pixel behavior can be covered by local JVM tests.
 */
internal fun renderPencilSketchPixels(source: IntArray, width: Int, height: Int): IntArray {
    require(width > 0 && height > 0)
    require(source.size == width * height)
    val luminance = FloatArray(source.size) { index ->
        val color = source[index]
        val red = (color ushr 16) and 0xff
        val green = (color ushr 8) and 0xff
        val blue = color and 0xff
        0.299f * red + 0.587f * green + 0.114f * blue
    }
    val output = IntArray(source.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val left = (x - 1).coerceAtLeast(0)
            val right = (x + 1).coerceAtMost(width - 1)
            val top = (y - 1).coerceAtLeast(0)
            val bottom = (y + 1).coerceAtMost(height - 1)
            val tl = luminance[top * width + left]
            val tc = luminance[top * width + x]
            val tr = luminance[top * width + right]
            val ml = luminance[y * width + left]
            val mr = luminance[y * width + right]
            val bl = luminance[bottom * width + left]
            val bc = luminance[bottom * width + x]
            val br = luminance[bottom * width + right]
            val gx = -tl - 2f * ml - bl + tr + 2f * mr + br
            val gy = -tl - 2f * tc - tr + bl + 2f * bc + br
            val edge = kotlin.math.sqrt(gx * gx + gy * gy).coerceAtMost(255f)
            val shade = luminance[y * width + x]
            val graphite = (255f - edge * 0.82f).coerceIn(0f, 255f)
            val paperShade = 0.88f + (shade / 255f) * 0.12f
            val value = (graphite * paperShade).toInt().coerceIn(0, 255)
            val alpha = (source[y * width + x] ushr 24) and 0xff
            output[y * width + x] = (alpha shl 24) or (value shl 16) or (value shl 8) or value
        }
    }
    return output
}

