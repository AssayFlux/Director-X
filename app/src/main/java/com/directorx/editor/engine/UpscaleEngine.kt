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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stub engine for video upscaling. See ROADMAP.md Tier A.5.
 *
 * Target: Real-ESRGAN x4plus and general-x4v3 via the ONNX Runtime that
 * already ships with ClearCut. The architecture is identical to
 * InpaintingEngine — same `OrtEnvironment` / `OrtSession` setup, same
 * tile-and-blend strategy for inputs larger than the model's expected size.
 *
 * ## Activation path
 *
 *   1. Host or mirror the pinned FP32 ONNX export `RealESRGAN_x4plus.onnx` (~67.1 MB) and
 *      `realesrgan-x4-anime-6b.onnx` (~5 MB) on a stable URL; record the
 *      SHA-256 in [docs/models.md](../../../../../../docs/models.md) §1
 *      (required before activation per R5.9b).
 *   2. Wire model download via `ModelDownloadManager` keyed by the
 *      [ModelVariant] enum.
 *   3. Implement [upscaleBitmap] using `OrtSession.run(...)` with input
 *      tensor `image` (NCHW, normalized to 0..1) and read back the upscaled
 *      tensor. Tile inputs into 256×256 chunks with 16-pixel overlap to
 *      avoid `VK_ERROR_OUT_OF_DEVICE_MEMORY` on mid-range Adreno GPUs.
 *   4. Same EP policy as InpaintingEngine (R6.2): default CPU EP, with
 *      per-EP probing for QNN / CoreML when the LiteRT migration lands.
 *   5. Surface model size in MB to the AI Tools panel so users see the
 *      download cost before tapping.
 *
 * ## License
 *
 * Real-ESRGAN implementation code is BSD-3-Clause. Model exports and weights
 * require independent provenance and redistribution review. The recorded
 * x4plus ONNX candidate has no published ONNX SHA-256; do not activate it
 * until the exact bytes are obtained, hashed, and graph-validated.
 */
enum class UpscaleModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

@Singleton
class UpscaleEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager
) {
    companion object {
        private const val TAG = "UpscaleEngine"
        const val TARGET_MODEL_FAMILY = "real-esrgan"
        const val TARGET_X4PLUS_FILENAME = "real-esrgan-x4plus-128.onnx"
        const val TARGET_X4PLUS_BYTES = 67_160_311L
        private const val MODEL_INPUT_SIZE = 128
        private const val MODEL_URL = "https://huggingface.co/latentdivergence/realesrgan-x4plus-onnx/resolve/d10b35d/real-esrgan-x4plus-128.onnx"
        private const val MODEL_SHA256 = "6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d"
        const val TARGET_X4V3_FILENAME = "realesrgan-general-x4v3.onnx"
        const val TARGET_X4V3_BYTES = 5_000_000L
        const val TARGET_SOURCE_URL = "https://github.com/xinntao/Real-ESRGAN"
        /** Tile size in pixels for the tile-and-blend strategy. */
        const val DEFAULT_TILE_SIZE_PX = 256
        /** Tile overlap to hide seams. */
        const val DEFAULT_TILE_OVERLAP_PX = 16
    }

    /**
     * Configuration for upscaling operations.
     *
     * @param scaleFactor Upscale multiplier: 2 (e.g., 720p->1440p) or 4 (e.g., 480p->1920p).
     * @param modelVariant Which Real-ESRGAN model to use.
     * @param quality Processing quality — affects tile size and overlap.
     */
    data class UpscaleConfig(
        val scaleFactor: Int = 4,
        val modelVariant: ModelVariant = ModelVariant.X4PLUS,
        val quality: Quality = Quality.BALANCED
    ) {
        init {
            require(scaleFactor in setOf(2, 4)) { "Scale factor must be 2 or 4" }
        }

        enum class ModelVariant(val filename: String, val sizeBytes: Long, val description: String) {
            /** Best quality, slower. ~17MB model, ~72ms/frame. */
            X4PLUS("RealESRGAN_x4plus.onnx", 70_000_000L, "Best quality (about 67MB)"),
            /** General-purpose x4v3 model; exact artifact pin is still required before activation. */
            GENERAL_X4V3("realesrgan-general-x4v3.onnx", 5_000_000L, "Fast preview (about 5MB)")
        }

        enum class Quality {
            /** Fastest: larger tiles, less overlap. May have slight seam artifacts. */
            FAST,
            /** Good balance of speed and quality. */
            BALANCED,
            /** Best quality: smaller tiles, more overlap. Slower but seamless. */
            HIGH
        }
    }

    /**
     * Result of an upscale operation on a single frame.
     *
     * @param outputBitmap The upscaled bitmap
     * @param originalWidth Source width
     * @param originalHeight Source height
     * @param upscaledWidth Output width
     * @param upscaledHeight Output height
     * @param processingTimeMs Inference time in milliseconds
     */
    data class UpscaleResult(
        val outputBitmap: Bitmap,
        val originalWidth: Int,
        val originalHeight: Int,
        val upscaledWidth: Int,
        val upscaledHeight: Int,
        val processingTimeMs: Long
    )

    /**
     * Result of a video upscale operation.
     *
     * @param outputUri URI to the upscaled video
     * @param framesProcessed Total frames upscaled
     * @param totalProcessingTimeMs Wall-clock processing time
     * @param averageFrameTimeMs Average per-frame inference time
     * @param outputWidth Final video width
     * @param outputHeight Final video height
     */
    data class VideoUpscaleResult(
        val outputUri: Uri,
        val framesProcessed: Int,
        val totalProcessingTimeMs: Long,
        val averageFrameTimeMs: Long,
        val outputWidth: Int,
        val outputHeight: Int
    )

    private val modelFile = File(context.filesDir, "models/upscale/$TARGET_X4PLUS_FILENAME")
    private val _modelState = MutableStateFlow(if (isModelReady()) UpscaleModelState.READY else UpscaleModelState.NOT_DOWNLOADED)
    val modelState: StateFlow<UpscaleModelState> = _modelState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()
    @Volatile private var cachedSession: OnnxSessionFactory.SessionHandle? = null

    private fun hasVerifiedModel(): Boolean = ModelDownloadManager.verifyChecksumOrDelete(
        file = modelFile, minimumBytes = TARGET_X4PLUS_BYTES, expectedSha256 = MODEL_SHA256
    )

    /** Whether the pinned x4plus model is present and checksum-valid. */
    fun isModelReady(variant: UpscaleConfig.ModelVariant = UpscaleConfig.ModelVariant.X4PLUS): Boolean =
        variant == UpscaleConfig.ModelVariant.X4PLUS && hasVerifiedModel()

    /**
     * Download a Real-ESRGAN model variant.
     *
     * @param variant Which model to download
     * @param onProgress Progress callback in [0.0, 1.0]
     */
    suspend fun downloadModel(
        variant: UpscaleConfig.ModelVariant = UpscaleConfig.ModelVariant.X4PLUS,
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        if (variant != UpscaleConfig.ModelVariant.X4PLUS) return@withContext false
        _modelState.value = UpscaleModelState.DOWNLOADING
        _downloadProgress.value = 0f
        try {
            modelFile.parentFile?.mkdirs()
            if (!hasVerifiedModel()) {
                modelDownloadManager.downloadFiles(
                    files = listOf(ModelDownloadManager.ModelFile(
                        url = MODEL_URL, targetFile = modelFile,
                        minimumBytes = TARGET_X4PLUS_BYTES, estimatedBytes = TARGET_X4PLUS_BYTES,
                        maxBytes = TARGET_X4PLUS_BYTES, displayName = "Real-ESRGAN x4plus",
                        sha256 = MODEL_SHA256, checksumRequired = true
                    )),
                    totalEstimateBytes = TARGET_X4PLUS_BYTES,
                    wifiOnly = wifiOnly,
                    onProgress = { p -> _downloadProgress.value = p.coerceIn(0f, 1f); onProgress(_downloadProgress.value) }
                )
            }
            val ready = hasVerifiedModel()
            _modelState.value = if (ready) UpscaleModelState.READY else UpscaleModelState.ERROR
            if (ready) { _downloadProgress.value = 1f; onProgress(1f) }
            ready
        } catch (cancelled: CancellationException) {
            _modelState.value = if (hasVerifiedModel()) UpscaleModelState.READY else UpscaleModelState.NOT_DOWNLOADED
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Real-ESRGAN download failed", failure)
            _modelState.value = if (hasVerifiedModel()) UpscaleModelState.READY else UpscaleModelState.ERROR
            false
        }
    }

    /**
     * Upscale a single frame using Real-ESRGAN.
     *
     * @param bitmap Input frame to upscale
     * @param config Upscale configuration
     * @param onProgress Progress callback in [0.0, 1.0]
     * @return UpscaleResult with the upscaled bitmap, or null on failure
     */
    suspend fun upscaleFrame(
        bitmap: Bitmap,
        config: UpscaleConfig = UpscaleConfig(),
        onProgress: (Float) -> Unit = {}
    ): UpscaleResult? = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0 ||
            bitmap.byteCount.toLong() > NativeProcessingPolicy.MAX_IMAGE_INPUT_BYTES ||
            config.modelVariant != UpscaleConfig.ModelVariant.X4PLUS || config.scaleFactor != 4 ||
            !hasVerifiedModel()
        ) return@withContext null
        val started = System.currentTimeMillis()
        var inputTensor: OnnxTensor? = null
        var result: ai.onnxruntime.OrtSession.Result? = null
        try {
            val session = synchronized(this@UpscaleEngine) {
                cachedSession?.session ?: OnnxSessionFactory.createSession(
                    OrtEnvironment.getEnvironment(), modelFile.absolutePath
                ).also { cachedSession = it }.session
            }
            // The exported graph is fixed to 128x128 RGB NCHW tiles. Do not
            // silently resize the full frame: tile it and stitch the 4x outputs.
            val outW = Math.multiplyExact(bitmap.width, 4)
            val outH = Math.multiplyExact(bitmap.height, 4)
            val outputPixels = IntArray(Math.multiplyExact(outW, outH))
            val source = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(source, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val tile = MODEL_INPUT_SIZE
            val tileOutput = tile * 4
            val tileCountX = (bitmap.width + tile - 1) / tile
            val tileCountY = (bitmap.height + tile - 1) / tile
            var completed = 0
            for (ty in 0 until tileCountY) for (tx in 0 until tileCountX) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val x0 = tx * tile
                val y0 = ty * tile
                val pixels = FloatArray(3 * tile * tile)
                for (y in 0 until tile) for (x in 0 until tile) {
                    val sx = (x0 + x).coerceAtMost(bitmap.width - 1)
                    val sy = (y0 + y).coerceAtMost(bitmap.height - 1)
                    val color = source[sy * bitmap.width + sx]
                    val i = y * tile + x
                    pixels[i] = ((color ushr 16) and 255) / 255f
                    pixels[tile * tile + i] = ((color ushr 8) and 255) / 255f
                    pixels[2 * tile * tile + i] = (color and 255) / 255f
                }
                inputTensor = OnnxTensor.createTensor(
                    OrtEnvironment.getEnvironment(), FloatBuffer.wrap(pixels),
                    longArrayOf(1, 3, tile.toLong(), tile.toLong())
                )
                result = session.run(mapOf(session.inputNames.first() to inputTensor!!))
                val raw = result!![0].value
                @Suppress("UNCHECKED_CAST")
                val planes = (raw as Array<Array<Array<FloatArray>>>)[0]
                require(planes.size == 3 && planes.all { it.size == tileOutput && it.all { row -> row.size == tileOutput } }) {
                    "Unexpected Real-ESRGAN output tensor shape"
                }
                for (oy in 0 until tileOutput) for (ox in 0 until tileOutput) {
                    val dx = x0 * 4 + ox
                    val dy = y0 * 4 + oy
                    if (dx >= outW || dy >= outH) continue
                    val dst = dy * outW + dx
                    val rr = (planes[0][oy][ox] * 255f).toInt().coerceIn(0, 255)
                    val gg = (planes[1][oy][ox] * 255f).toInt().coerceIn(0, 255)
                    val bb = (planes[2][oy][ox] * 255f).toInt().coerceIn(0, 255)
                    outputPixels[dst] = (0xff shl 24) or (rr shl 16) or (gg shl 8) or bb
                }
                result?.close(); result = null
                inputTensor?.close(); inputTensor = null
                completed++
                onProgress(completed.toFloat() / (tileCountX * tileCountY))
            }
            // Edge tiles are padded by replication; crop to exact 4x dimensions.
            val output = Bitmap.createBitmap(outputPixels, outW, outH, Bitmap.Config.ARGB_8888)
            UpscaleResult(output, bitmap.width, bitmap.height, outW, outH, System.currentTimeMillis() - started)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Real-ESRGAN inference failed", failure)
            null
        } finally {
            result?.close()
            inputTensor?.close()
        }
    }

    /**
     * Upscale an entire video, processing each frame through Real-ESRGAN.
     *
     * @param uri Source video URI
     * @param config Upscale configuration
     * @param outputUri Destination URI for the upscaled video
     * @param onProgress Progress callback in [0.0, 1.0]
     * @return VideoUpscaleResult, or null on failure
     */
    suspend fun upscaleVideo(
        uri: Uri,
        config: UpscaleConfig = UpscaleConfig(),
        outputUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): VideoUpscaleResult? = withContext(Dispatchers.IO) {
        // Video export is intentionally not reported as available until the
        // decoder/encoder path can preserve timestamps, rotation, audio and
        // cancellation transactionally. Bitmap inference is the validated unit.
        AppLog.w(TAG, "Video upscale export path is not integrated yet")
        null
    }

    @Synchronized
    fun release() {
        cachedSession?.close()
        cachedSession = null
    }

    fun deleteModel(): Boolean {
        release()
        val deleted = modelDownloadManager.removeModel(modelFile)
        _modelState.value = UpscaleModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return deleted
    }
}
