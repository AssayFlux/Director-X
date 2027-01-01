package com.directorx.editor.engine

import kotlin.math.roundToInt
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
 * Optional Real-ESRGAN x4plus ONNX engine.
 *
 * The user explicitly downloads the checksum-pinned model. Frames are
 * processed in overlapping 128px tiles, with bounded source/output dimensions,
 * then encoded as a video sequence with source audio retained via AAC re-encoding.
 * Export remains subject to device validation and memory limits.
 */
enum class UpscaleModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

@Singleton
class UpscaleEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager,
    private val ffmpegEngine: FFmpegEngine
) {
    companion object {
        private const val TAG = "UpscaleEngine"
        const val TARGET_MODEL_FAMILY = "real-esrgan"
        const val TARGET_X4PLUS_FILENAME = "real-esrgan-x4plus-128.onnx"
        const val TARGET_X4PLUS_BYTES = 67_160_311L
        private const val MODEL_INPUT_SIZE = 128
        private const val MODEL_URL = "https://huggingface.co/bukuroo/RealESRGAN-ONNX/resolve/a1f365e2ef85ca5d4c66325e76bc7e26374c9642/real-esrgan-x4plus-128.onnx"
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
    private val _modelState = MutableStateFlow(UpscaleModelState.NOT_DOWNLOADED)
    val modelState: StateFlow<UpscaleModelState> = _modelState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()
    @Volatile private var cachedSession: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var verifiedModelLength: Long = -1L
    @Volatile private var verifiedModelModified: Long = -1L

    /** Avoid hashing a 67 MB model for every frame after the immutable file is verified. */
    @Synchronized
    private fun hasVerifiedModel(): Boolean {
        if (!modelFile.isFile) return false
        val length = modelFile.length()
        val modified = modelFile.lastModified()
        if (length == verifiedModelLength && modified == verifiedModelModified) return true
        val verified = ModelDownloadManager.verifyChecksumOrDelete(
            file = modelFile, minimumBytes = TARGET_X4PLUS_BYTES, expectedSha256 = MODEL_SHA256
        )
        if (verified) {
            verifiedModelLength = modelFile.length()
            verifiedModelModified = modelFile.lastModified()
        } else {
            verifiedModelLength = -1L
            verifiedModelModified = -1L
            // State transitions are owned by verify/download callers; do not
            // overwrite a concurrent DOWNLOADING state here.
        }
        return verified
    }

    /** Whether the pinned x4plus model is present and checksum-valid. */
    fun isModelReady(variant: UpscaleConfig.ModelVariant = UpscaleConfig.ModelVariant.X4PLUS): Boolean =
        variant == UpscaleConfig.ModelVariant.X4PLUS && _modelState.value == UpscaleModelState.READY

    suspend fun verifyModel(): Boolean = withContext(Dispatchers.IO) {
        val verified = hasVerifiedModel()
        if (_modelState.value != UpscaleModelState.DOWNLOADING) {
            _modelState.value = when {
                verified -> UpscaleModelState.READY
                modelFile.exists() -> UpscaleModelState.ERROR
                else -> UpscaleModelState.NOT_DOWNLOADED
            }
        }
        verified
    }

    /**
     * Download a Real-ESRGAN model variant.
     *
     * @param variant Which model to download
     * @param onProgress Progress callback in [0.0, 1.0]
     */
    suspend fun downloadModel(
        variant: UpscaleConfig.ModelVariant = UpscaleConfig.ModelVariant.X4PLUS,
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {},
        onTransferProgress: (ModelDownloadManager.TransferProgress) -> Unit = {},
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
                    onProgress = { p -> _downloadProgress.value = p.coerceIn(0f, 1f); onProgress(_downloadProgress.value) },
                    onTransferProgress = onTransferProgress,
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
            require(outW.toLong() * outH.toLong() <= 16_000_000L) {
                "Upscaled frame exceeds the safe output pixel budget"
            }
            val outputPixels = IntArray(Math.multiplyExact(outW, outH))
            val source = IntArray(Math.multiplyExact(bitmap.width, bitmap.height))
            bitmap.getPixels(source, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val tile = MODEL_INPUT_SIZE
            val tileOutput = tile * 4
            val overlap = 16
            val stride = tile - overlap
            val tileCountX = if (bitmap.width <= tile) 1 else ((bitmap.width - tile + stride - 1) / stride) + 1
            val tileCountY = if (bitmap.height <= tile) 1 else ((bitmap.height - tile + stride - 1) / stride) + 1
            var completed = 0
            for (ty in 0 until tileCountY) for (tx in 0 until tileCountX) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val x0 = tx * stride
                val y0 = ty * stride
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
                // Adjacent tiles overlap by exactly (tile - stride) source
                // pixels. Split that overlap evenly between both tiles; cropping
                // the full overlap from each side leaves uncovered output strips.
                val crop = AiInferenceGeometry.tileCropPixels(overlap, scaleFactor = 4)
                val cropLeft = if (tx == 0) 0 else crop
                val cropTop = if (ty == 0) 0 else crop
                val cropRight = if (tx == tileCountX - 1) tileOutput else tileOutput - crop
                val cropBottom = if (ty == tileCountY - 1) tileOutput else tileOutput - crop
                for (oy in cropTop until cropBottom) for (ox in cropLeft until cropRight) {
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
        val startedAt = System.currentTimeMillis()
        if (!hasVerifiedModel() || config.modelVariant != UpscaleConfig.ModelVariant.X4PLUS ||
            config.scaleFactor != 4
        ) return@withContext null

        val retriever = android.media.MediaMetadataRetriever()
        var workspace: File? = null
        var destination: File? = null
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: return@withContext null
            val metadataWidth = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: return@withContext null
            val metadataHeight = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: return@withContext null
            val rotation = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull() ?: 0
            val fpsValue = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
            )?.toFloatOrNull()?.takeIf { it.isFinite() && it in 1f..120f } ?: 30f
            val fps = fpsValue.roundToInt().coerceIn(1, 120)
            if (durationMs <= 0L || metadataWidth <= 0 || metadataHeight <= 0 ||
                metadataWidth.toLong() * metadataHeight > 80_000_000L
            ) return@withContext null

            val intervalUs = (1_000_000.0 / fps).toLong().coerceAtLeast(1L)
            val durationUs = durationMs * 1_000L
            val estimatedFrames = kotlin.math.ceil(durationUs.toDouble() / intervalUs).toLong() + 1L
            if (estimatedFrames !in 1L..9_000L) {
                AppLog.w(TAG, "Real-ESRGAN export exceeds the 9,000-frame processing limit")
                return@withContext null
            }
            val totalFrames = estimatedFrames.toInt()
            val target = outputUri.path?.let(::File) ?: return@withContext null
            destination = target
            target.parentFile?.mkdirs()
            target.delete()
            val frameDir = File(context.cacheDir, "upscale-frames-${System.currentTimeMillis()}")
            check(frameDir.mkdirs()) { "Could not create upscale frame workspace" }
            workspace = frameDir

            var outputWidth = 0
            var outputHeight = 0
            var totalInferenceMs = 0L
            val maxInputDimension = 1280
            for (index in 0 until totalFrames) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val timeUs = (index.toLong() * intervalUs).coerceAtMost(durationUs)
                val decoded = retriever.getFrameAtTime(
                    timeUs,
                    android.media.MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: error("Could not decode source frame $index")
                val oriented = VideoFrameOrientation.normalize(decoded, rotation, metadataWidth, metadataHeight)
                var input = oriented
                var upscaled: Bitmap? = null
                try {
                    val areaScale = kotlin.math.sqrt(1_000_000.0 / (oriented.width.toDouble() * oriented.height.toDouble())).toFloat()
                    val scale = minOf(
                        1f,
                        maxInputDimension.toFloat() / maxOf(oriented.width, oriented.height),
                        areaScale
                    )
                    if (scale < 1f) {
                        input = Bitmap.createScaledBitmap(
                            oriented,
                            (oriented.width * scale).toInt().coerceAtLeast(1),
                            (oriented.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    }
                    val result = upscaleFrame(input, config) { tileProgress ->
                        onProgress(((index + tileProgress) / totalFrames.toFloat()) * 0.9f)
                    } ?: error("Real-ESRGAN inference failed for frame $index")
                    upscaled = result.outputBitmap
                    totalInferenceMs += result.processingTimeMs
                    if (index == 0) {
                        outputWidth = result.upscaledWidth
                        outputHeight = result.upscaledHeight
                    } else {
                        check(result.upscaledWidth == outputWidth && result.upscaledHeight == outputHeight) {
                            "Source video changed frame dimensions during upscaling"
                        }
                    }
                    val frameFile = File(frameDir, "frame_%05d.png".format(index))
                    frameFile.outputStream().use { stream ->
                        check(result.outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                            "Could not encode upscaled frame $index"
                        }
                    }
                } finally {
                    upscaled?.recycle()
                    if (input !== oriented) input.recycle()
                    if (oriented !== decoded) oriented.recycle()
                    decoded.recycle()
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
                AppLog.e(TAG, ffmpegEngine.failureMessageOr("FFmpeg could not encode the upscaled frame sequence"))
                target.delete()
                return@withContext null
            }
            onProgress(1f)
            VideoUpscaleResult(
                outputUri = outputUri,
                framesProcessed = totalFrames,
                totalProcessingTimeMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                averageFrameTimeMs = if (totalFrames > 0) totalInferenceMs / totalFrames else 0L,
                outputWidth = outputWidth,
                outputHeight = outputHeight
            )
        } catch (cancelled: CancellationException) {
            destination?.delete()
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "Real-ESRGAN video upscale failed", failure)
            destination?.delete()
            null
        } finally {
            runCatching { retriever.release() }
            workspace?.deleteRecursively()
        }
    }

    @Synchronized
    fun release() {
        cachedSession?.close()
        cachedSession = null
    }

    fun deleteModel(): Boolean {
        release()
        val deleted = modelDownloadManager.removeModel(modelFile)
        verifiedModelLength = -1L
        verifiedModelModified = -1L
        _modelState.value = UpscaleModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return deleted
    }
}
