package com.directorx.editor.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import com.directorx.editor.engine.segmentation.SegmentationResult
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
import kotlin.math.roundToInt

enum class VideoMattingModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

/**
 * On-device MODNet portrait matting for the Pro HD background-removal path.
 *
 * Model source: Xenova's Apache-2.0 ONNX conversion of ZHKKKe/MODNet.
 * Inference uses the app's pinned ONNX Runtime Android dependency and its
 * XNNPACK-first / CPU-fallback session factory. No frame is uploaded.
 */
@Singleton
class VideoMattingEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager,
) : AutoCloseable {
    companion object {
        private const val TAG = "VideoMattingEngine"
        const val TARGET_MODEL_FAMILY = "modnet"
        const val TARGET_MODEL_FILENAME = "modnet-portrait-quantized.onnx"
        const val TARGET_MODEL_BYTES = 6_950_000L
        const val TARGET_SOURCE_URL =
            "https://huggingface.co/Xenova/modnet/resolve/fa2fa546052fba4c08921230a26cc69a333fca12/onnx/model_quantized.onnx"
        const val TARGET_MODEL_SHA256 =
            "92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a"
        private const val MIN_MODEL_BYTES = 6_000_000L
        private const val MAX_MODEL_BYTES = 7_000_000L
        private const val INPUT_SIZE = 512
        // Bound per-frame working memory to 4K UHD so oversized 8K input fails closed.
        private const val MAX_FRAME_PIXELS = 8_294_400L
        private const val INPUT_NAME = "input"
        private const val OUTPUT_NAME = "output"

        internal fun isFrameWithinBudget(width: Int, height: Int): Boolean =
            width > 0 && height > 0 && width.toLong() * height.toLong() <= MAX_FRAME_PIXELS
    }

    enum class Quality { PREVIEW, EXPORT }
    enum class BackgroundMode { TRANSPARENT, BLUR, IMAGE, COLOR }

    data class MattingConfig(
        val quality: Quality = Quality.PREVIEW,
        val backgroundMode: BackgroundMode = BackgroundMode.TRANSPARENT,
        val backgroundColor: Int = Color.GREEN,
        val backgroundImageUri: Uri? = null,
        val blurRadius: Int = 25,
        val downsampleRatio: Float = 0.5f,
    )

    data class MattingResult(
        val alphaMatte: Bitmap,
        val processingTimeMs: Long,
    )

    private val modelFile = File(context.filesDir, "models/matting/$TARGET_MODEL_FILENAME")
    private val _modelState = MutableStateFlow(VideoMattingModelState.NOT_DOWNLOADED)
    val modelState: StateFlow<VideoMattingModelState> = _modelState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    @Volatile private var sessionHandle: OnnxSessionFactory.SessionHandle? = null

    private fun hasVerifiedModel(): Boolean = ModelDownloadManager.verifyChecksumOrDelete(
        file = modelFile,
        minimumBytes = MIN_MODEL_BYTES,
        expectedSha256 = TARGET_MODEL_SHA256,
    )

    fun isModelReady(): Boolean =
        _modelState.value == VideoMattingModelState.READY &&
            modelFile.isFile && modelFile.length() in MIN_MODEL_BYTES..MAX_MODEL_BYTES

    suspend fun verifyModel(): Boolean = withContext(Dispatchers.IO) {
        val ready = hasVerifiedModel()
        if (_modelState.value != VideoMattingModelState.DOWNLOADING) {
            _modelState.value = if (ready) VideoMattingModelState.READY
            else if (modelFile.exists()) VideoMattingModelState.ERROR
            else VideoMattingModelState.NOT_DOWNLOADED
        }
        ready
    }

    suspend fun downloadModel(
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {},
        onTransferProgress: (ModelDownloadManager.TransferProgress) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        _modelState.value = VideoMattingModelState.DOWNLOADING
        _downloadProgress.value = 0f
        try {
            modelFile.parentFile?.mkdirs()
            if (!hasVerifiedModel()) {
                modelDownloadManager.downloadFiles(
                    files = listOf(
                        ModelDownloadManager.ModelFile(
                            url = TARGET_SOURCE_URL,
                            targetFile = modelFile,
                            minimumBytes = MIN_MODEL_BYTES,
                            estimatedBytes = TARGET_MODEL_BYTES,
                            maxBytes = MAX_MODEL_BYTES,
                            displayName = "MODNet portrait matting",
                            sha256 = TARGET_MODEL_SHA256,
                            checksumRequired = true,
                        )
                    ),
                    totalEstimateBytes = TARGET_MODEL_BYTES,
                    wifiOnly = wifiOnly,
                    onProgress = { value ->
                        _downloadProgress.value = value.coerceIn(0f, 1f)
                        onProgress(_downloadProgress.value)
                    },
                    onTransferProgress = onTransferProgress,
                )
            }
            val ready = hasVerifiedModel()
            _modelState.value = if (ready) VideoMattingModelState.READY else VideoMattingModelState.ERROR
            if (ready) {
                _downloadProgress.value = 1f
                onProgress(1f)
            }
            ready
        } catch (cancelled: CancellationException) {
            _modelState.value = if (hasVerifiedModel()) VideoMattingModelState.READY
            else VideoMattingModelState.NOT_DOWNLOADED
            _downloadProgress.value = 0f
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "MODNet model download failed", failure)
            _modelState.value = if (hasVerifiedModel()) VideoMattingModelState.READY
            else VideoMattingModelState.ERROR
            _downloadProgress.value = 0f
            false
        }
    }

    /** Close the active inference session and remove only the optional MODNet payload. */
    @Synchronized
    fun deleteModel(): Boolean {
        sessionHandle?.close()
        sessionHandle = null
        val removed = modelDownloadManager.removeModel(modelFile)
        _modelState.value = VideoMattingModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return removed
    }

    /**
     * Returns an 8-bit alpha mask at the source frame dimensions. The ONNX
     * graph accepts NCHW RGB float input; MODNet preprocessing is [-1, 1].
     */
    @Synchronized
    fun segment(bitmap: Bitmap): SegmentationResult? {
        if (!isModelReady()) return null
        if (!isFrameWithinBudget(bitmap.width, bitmap.height)) {
            AppLog.w(TAG, "Skipping MODNet frame outside the 4K pixel budget: ${bitmap.width}x${bitmap.height}")
            return null
        }
        val startedAt = System.nanoTime()
        var modelInput: Bitmap? = null
        var tensor: OnnxTensor? = null
        var result: ai.onnxruntime.OrtSession.Result? = null
        return try {
            val session = getOrCreateSession() ?: return null
            val geometry = MattingInputGeometry.create(bitmap.width, bitmap.height, INPUT_SIZE)
            modelInput = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
            Canvas(modelInput!!).apply {
                // MODNet expects normalized RGB input. A neutral 127 gray pad maps
                // to approximately zero after [-1, 1] normalization.
                drawColor(Color.rgb(127, 127, 127))
                drawBitmap(
                    bitmap,
                    null,
                    Rect(
                        geometry.contentLeft,
                        geometry.contentTop,
                        geometry.contentLeft + geometry.contentWidth,
                        geometry.contentTop + geometry.contentHeight,
                    ),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG),
                )
            }
            val argb = IntArray(INPUT_SIZE * INPUT_SIZE)
            modelInput!!.getPixels(argb, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            val planeSize = INPUT_SIZE * INPUT_SIZE
            val input = FloatArray(planeSize * 3)
            for (index in argb.indices) {
                val pixel = argb[index]
                input[index] = (((pixel shr 16) and 0xFF) / 127.5f) - 1f
                input[planeSize + index] = (((pixel shr 8) and 0xFF) / 127.5f) - 1f
                input[planeSize * 2 + index] = ((pixel and 0xFF) / 127.5f) - 1f
            }
            tensor = OnnxTensor.createTensor(
                OrtEnvironment.getEnvironment(),
                FloatBuffer.wrap(input),
                longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
            )
            result = session.run(mapOf(INPUT_NAME to tensor))
            val raw = result[0].value
            @Suppress("UNCHECKED_CAST")
            val output = raw as? Array<Array<Array<FloatArray>>>
                ?: throw IllegalStateException("Unexpected MODNet output tensor type")
            require(output.size == 1 && output[0].size == 1 &&
                output[0][0].size == INPUT_SIZE &&
                output[0][0].all { it.size == INPUT_SIZE }
            ) { "Unexpected MODNet output tensor shape" }

            val lowResolution = output[0][0]
            val mask = ByteArray(bitmap.width * bitmap.height)
            var confidenceSum = 0f
            for (y in 0 until bitmap.height) {
                val sourceY = geometry.modelYForSourcePixel(y).coerceIn(0f, (INPUT_SIZE - 1).toFloat())
                val y0 = sourceY.toInt()
                val y1 = (y0 + 1).coerceAtMost(INPUT_SIZE - 1)
                val fy = sourceY - y0
                for (x in 0 until bitmap.width) {
                    val sourceX = geometry.modelXForSourcePixel(x).coerceIn(0f, (INPUT_SIZE - 1).toFloat())
                    val x0 = sourceX.toInt()
                    val x1 = (x0 + 1).coerceAtMost(INPUT_SIZE - 1)
                    val fx = sourceX - x0
                    val top = lowResolution[y0][x0] * (1f - fx) + lowResolution[y0][x1] * fx
                    val bottom = lowResolution[y1][x0] * (1f - fx) + lowResolution[y1][x1] * fx
                    val alpha = (top * (1f - fy) + bottom * fy).coerceIn(0f, 1f)
                    val value = (alpha * 255f).roundToInt().coerceIn(0, 255)
                    mask[y * bitmap.width + x] = value.toByte()
                    confidenceSum += alpha
                }
            }
            SegmentationResult(
                mask = mask,
                width = bitmap.width,
                height = bitmap.height,
                confidence = confidenceSum / mask.size.coerceAtLeast(1),
            )
        } catch (failure: Exception) {
            AppLog.e(TAG, "MODNet frame inference failed", failure)
            null
        } finally {
            try { result?.close() } catch (_: Exception) {}
            try { tensor?.close() } catch (_: Exception) {}
            try { modelInput?.recycle() } catch (_: Exception) {}
            AppLog.d(TAG, "MODNet frame processed in ${(System.nanoTime() - startedAt) / 1_000_000} ms")
        }
    }

    suspend fun processFrame(
        bitmap: Bitmap,
        @Suppress("UNUSED_PARAMETER") config: MattingConfig = MattingConfig(),
    ): MattingResult? = withContext(Dispatchers.Default) {
        val startedAt = System.nanoTime()
        val result = segment(bitmap) ?: return@withContext null
        val pixels = IntArray(result.mask.size) { index ->
            val alpha = result.mask[index].toInt() and 0xFF
            Color.argb(255, alpha, alpha, alpha)
        }
        MattingResult(
            alphaMatte = Bitmap.createBitmap(pixels, result.width, result.height, Bitmap.Config.ARGB_8888),
            processingTimeMs = (System.nanoTime() - startedAt) / 1_000_000L,
        )
    }

    @Synchronized
    private fun getOrCreateSession(): ai.onnxruntime.OrtSession? {
        sessionHandle?.let { return it.session }
        if (!hasVerifiedModel()) {
            _modelState.value = VideoMattingModelState.ERROR
            return null
        }
        return try {
            OnnxSessionFactory.createSession(
                OrtEnvironment.getEnvironment(),
                modelFile.absolutePath,
            ).also { handle ->
                require(INPUT_NAME in handle.session.inputNames) { "MODNet input '$INPUT_NAME' is missing" }
                require(OUTPUT_NAME in handle.session.outputNames) { "MODNet output '$OUTPUT_NAME' is missing" }
                sessionHandle = handle
            }.session
        } catch (failure: Exception) {
            AppLog.e(TAG, "Could not create MODNet ONNX session", failure)
            _modelState.value = VideoMattingModelState.ERROR
            null
        }
    }

    @Synchronized
    override fun close() {
        try { sessionHandle?.close() } catch (_: Exception) {}
        sessionHandle = null
    }
}
