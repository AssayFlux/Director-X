package com.directorx.editor.engine

import android.content.Context
import android.graphics.Bitmap
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import javax.inject.Inject
import javax.inject.Singleton

enum class TapSegmentModelState { NOT_DOWNLOADED, DOWNLOADING, READY, ERROR }

/**
 * Single-frame, point-prompt object segmentation using the Apache-2.0 SAM 2.1
 * Hiera-Tiny image-mode ONNX export. This model does not include SAM2 video
 * memory/propagation; callers must treat the returned mask as a frame mask.
 */
@Singleton
class TapToSegmentEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelDownloadManager: ModelDownloadManager,
) {
    companion object {
        private const val TAG = "TapToSegmentEngine"
        const val MODEL_BYTES = 130_129_714L
        private const val ENCODER_BYTES = 109_473_919L
        private const val DECODER_BYTES = 20_655_795L
        private const val ENCODER_URL =
            "https://huggingface.co/cstr/sam2.1-hiera-tiny-ONNX/resolve/faf41b83f58802f81d241f941bc71490799871bc/encoder.onnx"
        private const val DECODER_URL =
            "https://huggingface.co/cstr/sam2.1-hiera-tiny-ONNX/resolve/faf41b83f58802f81d241f941bc71490799871bc/decoder.onnx"
        private const val ENCODER_SHA256 =
            "4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5"
        private const val DECODER_SHA256 =
            "0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247"
        private const val INPUT_SIZE = 1024
        private const val MASK_SIZE = 256
        private const val MAX_INPUT_PIXELS = 8_000_000L
        private const val MAX_PROMPTS = 16
    }

    data class PointPrompt(
        /** X coordinate in source bitmap pixels. */
        val x: Float,
        /** Y coordinate in source bitmap pixels. */
        val y: Float,
        /** Positive selects the object; negative excludes background/other objects. */
        val isPositive: Boolean = true,
    )

    data class SegmentResult(
        val maskBitmap: Bitmap,
        val confidence: Float,
        val processingTimeMs: Long,
    )

    private val encoderFile = File(context.filesDir, "models/sam2/encoder.onnx")
    private val decoderFile = File(context.filesDir, "models/sam2/decoder.onnx")
    @Volatile private var verifiedEncoderLength: Long = -1L
    @Volatile private var verifiedEncoderModified: Long = -1L
    @Volatile private var verifiedDecoderLength: Long = -1L
    @Volatile private var verifiedDecoderModified: Long = -1L
    private val _modelState = MutableStateFlow(TapSegmentModelState.NOT_DOWNLOADED)
    val modelState: StateFlow<TapSegmentModelState> = _modelState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    @Volatile private var encoderHandle: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var decoderHandle: OnnxSessionFactory.SessionHandle? = null

    /** Cheap UI/preflight check. Full SHA-256 verification is always done on the IO path before inference. */
    fun isModelReady(): Boolean = _modelState.value == TapSegmentModelState.READY

    suspend fun verifyModel(): Boolean = withContext(Dispatchers.IO) {
        val verified = hasVerifiedModel()
        if (_modelState.value != TapSegmentModelState.DOWNLOADING) {
            _modelState.value = when {
                verified -> TapSegmentModelState.READY
                encoderFile.exists() || decoderFile.exists() -> TapSegmentModelState.ERROR
                else -> TapSegmentModelState.NOT_DOWNLOADED
            }
        }
        verified
    }

    @Synchronized
    private fun hasVerifiedModel(): Boolean {
        if (!encoderFile.isFile || encoderFile.length() != ENCODER_BYTES ||
            !decoderFile.isFile || decoderFile.length() != DECODER_BYTES
        ) return false
        val encoderLength = encoderFile.length()
        val encoderModified = encoderFile.lastModified()
        val decoderLength = decoderFile.length()
        val decoderModified = decoderFile.lastModified()
        if (encoderLength == verifiedEncoderLength && encoderModified == verifiedEncoderModified &&
            decoderLength == verifiedDecoderLength && decoderModified == verifiedDecoderModified
        ) return true
        val verified = ModelDownloadManager.verifyChecksumOrDelete(
            encoderFile, ENCODER_BYTES, ENCODER_SHA256
        ) && ModelDownloadManager.verifyChecksumOrDelete(
            decoderFile, DECODER_BYTES, DECODER_SHA256
        )
        if (verified) {
            verifiedEncoderLength = encoderFile.length()
            verifiedEncoderModified = encoderFile.lastModified()
            verifiedDecoderLength = decoderFile.length()
            verifiedDecoderModified = decoderFile.lastModified()
        } else {
            verifiedEncoderLength = -1L
            verifiedEncoderModified = -1L
            verifiedDecoderLength = -1L
            verifiedDecoderModified = -1L
            // State transitions are owned by verify/download callers; do not
            // overwrite a concurrent DOWNLOADING state here.
        }
        return verified
    }

    suspend fun downloadModel(
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        _modelState.value = TapSegmentModelState.DOWNLOADING
        _downloadProgress.value = 0f
        try {
            encoderFile.parentFile?.mkdirs()
            if (!hasVerifiedModel()) {
                modelDownloadManager.downloadFiles(
                    files = listOf(
                        ModelDownloadManager.ModelFile(
                            url = ENCODER_URL,
                            targetFile = encoderFile,
                            minimumBytes = ENCODER_BYTES,
                            estimatedBytes = ENCODER_BYTES,
                            maxBytes = ENCODER_BYTES,
                            displayName = "SAM 2.1 Hiera Tiny encoder",
                            sha256 = ENCODER_SHA256,
                            checksumRequired = true,
                        ),
                        ModelDownloadManager.ModelFile(
                            url = DECODER_URL,
                            targetFile = decoderFile,
                            minimumBytes = DECODER_BYTES,
                            estimatedBytes = DECODER_BYTES,
                            maxBytes = DECODER_BYTES,
                            displayName = "SAM 2.1 Hiera Tiny decoder",
                            sha256 = DECODER_SHA256,
                            checksumRequired = true,
                        ),
                    ),
                    totalEstimateBytes = MODEL_BYTES,
                    wifiOnly = wifiOnly,
                    onProgress = { progress ->
                        _downloadProgress.value = progress.coerceIn(0f, 1f)
                        onProgress(_downloadProgress.value)
                    },
                )
            }
            val ready = hasVerifiedModel()
            _modelState.value = if (ready) TapSegmentModelState.READY else TapSegmentModelState.ERROR
            if (ready) {
                _downloadProgress.value = 1f
                onProgress(1f)
            }
            ready
        } catch (cancelled: CancellationException) {
            _modelState.value = if (hasVerifiedModel()) TapSegmentModelState.READY else TapSegmentModelState.NOT_DOWNLOADED
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "SAM 2.1 model download failed", failure)
            _modelState.value = if (hasVerifiedModel()) TapSegmentModelState.READY else TapSegmentModelState.ERROR
            false
        }
    }

    suspend fun segment(
        bitmap: Bitmap,
        prompts: List<PointPrompt>,
    ): SegmentResult? = withContext(Dispatchers.Default) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0 ||
            bitmap.width.toLong() * bitmap.height > MAX_INPUT_PIXELS ||
            prompts.isEmpty() || prompts.size > MAX_PROMPTS ||
            prompts.any { !it.x.isFinite() || !it.y.isFinite() ||
                it.x !in 0f..(bitmap.width - 1).toFloat() ||
                it.y !in 0f..(bitmap.height - 1).toFloat() } ||
            !hasVerifiedModel()
        ) return@withContext null

        val startedAt = System.currentTimeMillis()
        val env = OrtEnvironment.getEnvironment()
        var resized: Bitmap? = null
        var imageTensor: OnnxTensor? = null
        var encoderResult: ai.onnxruntime.OrtSession.Result? = null
        var coordsTensor: OnnxTensor? = null
        var labelsTensor: OnnxTensor? = null
        var decoderResult: ai.onnxruntime.OrtSession.Result? = null
        try {
            // SAM 2 expects the longest image side resized to 1024, with
            // zero padding on the right/bottom. Stretching non-square frames
            // to 1024x1024 distorts both the image and prompt coordinates.
            val resizeScale = INPUT_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
            val resizedWidth = (bitmap.width * resizeScale).roundToInt().coerceIn(1, INPUT_SIZE)
            val resizedHeight = (bitmap.height * resizeScale).roundToInt().coerceIn(1, INPUT_SIZE)
            val modelInput = if (resizedWidth == bitmap.width && resizedHeight == bitmap.height) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, resizedWidth, resizedHeight, true).also { resized = it }
            }
            val pixels = IntArray(Math.multiplyExact(resizedWidth, resizedHeight))
            modelInput.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, resizedHeight)
            val values = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
            val plane = INPUT_SIZE * INPUT_SIZE
            val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
            val std = floatArrayOf(0.229f, 0.224f, 0.225f)
            for (y in 0 until resizedHeight) {
                for (x in 0 until resizedWidth) {
                    val color = pixels[y * resizedWidth + x]
                    val index = y * INPUT_SIZE + x
                    values[index] = (((color ushr 16) and 255) / 255f - mean[0]) / std[0]
                    values[plane + index] = (((color ushr 8) and 255) / 255f - mean[1]) / std[1]
                    values[2 * plane + index] = ((color and 255) / 255f - mean[2]) / std[2]
                }
            }
            imageTensor = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(values),
                longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
            )
            val encoderSession = synchronized(this@TapToSegmentEngine) {
                encoderHandle?.session ?: OnnxSessionFactory.createSession(
                    env, encoderFile.absolutePath
                ).also { encoderHandle = it }.session
            }
            encoderResult = encoderSession.run(mapOf("image" to imageTensor!!))

            val coordinates = FloatArray(prompts.size * 2)
            val labels = LongArray(prompts.size)
            prompts.forEachIndexed { index, prompt ->
                coordinates[index * 2] = prompt.x * resizeScale
                coordinates[index * 2 + 1] = prompt.y * resizeScale
                labels[index] = if (prompt.isPositive) 1L else 0L
            }
            coordsTensor = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(coordinates),
                longArrayOf(1, prompts.size.toLong(), 2),
            )
            labelsTensor = OnnxTensor.createTensor(
                env, LongBuffer.wrap(labels),
                longArrayOf(1, prompts.size.toLong()),
            )

            val encoderOutputs = mapOf(
                "image_embed" to encoderResult!!.get("image_embed").get() as OnnxTensor,
                "high_res_0" to encoderResult!!.get("high_res_0").get() as OnnxTensor,
                "high_res_1" to encoderResult!!.get("high_res_1").get() as OnnxTensor,
                "point_coords" to coordsTensor!!,
                "point_labels" to labelsTensor!!,
            )
            val decoderSession = synchronized(this@TapToSegmentEngine) {
                decoderHandle?.session ?: OnnxSessionFactory.createSession(
                    env, decoderFile.absolutePath
                ).also { decoderHandle = it }.session
            }
            decoderResult = decoderSession.run(encoderOutputs)

            @Suppress("UNCHECKED_CAST")
            val maskBatch = (decoderResult!!.get("mask_logits").get() as OnnxTensor)
                .value as Array<Array<Array<FloatArray>>>
            @Suppress("UNCHECKED_CAST")
            val iouBatch = (decoderResult!!.get("iou").get() as OnnxTensor)
                .value as Array<FloatArray>
            val masks = maskBatch[0]
            val scores = iouBatch[0]
            require(masks.size == 4 && scores.size == 4 &&
                masks.all { it.size == MASK_SIZE && it.all { row -> row.size == MASK_SIZE } }) {
                "Unexpected SAM 2.1 decoder output shape"
            }
            val candidateIndices = if (prompts.size == 1 && prompts[0].isPositive) 1..3 else 0..0
            val bestIndex = candidateIndices.maxByOrNull { scores[it] } ?: 0
            val logits = masks[bestIndex]
            // Decoder logits cover the padded 1024-square input. Crop away
            // the padded region before scaling the mask back to source aspect.
            val maskContentWidth = (resizedWidth.toFloat() * MASK_SIZE / INPUT_SIZE)
                .roundToInt().coerceIn(1, MASK_SIZE)
            val maskContentHeight = (resizedHeight.toFloat() * MASK_SIZE / INPUT_SIZE)
                .roundToInt().coerceIn(1, MASK_SIZE)
            val outputScale = minOf(1f, 512f / maxOf(bitmap.width, bitmap.height))
            val outputWidth = (bitmap.width * outputScale).roundToInt().coerceAtLeast(2)
            val outputHeight = (bitmap.height * outputScale).roundToInt().coerceAtLeast(2)
            val output = IntArray(Math.multiplyExact(outputWidth, outputHeight))
            for (y in 0 until outputHeight) {
                val sourceY = (((y + 0.5f) * maskContentHeight / outputHeight) - 0.5f)
                    .coerceIn(0f, (maskContentHeight - 1).toFloat())
                val y0 = sourceY.toInt()
                val y1 = (y0 + 1).coerceAtMost(maskContentHeight - 1)
                val fy = sourceY - y0
                for (x in 0 until outputWidth) {
                    val sourceX = (((x + 0.5f) * maskContentWidth / outputWidth) - 0.5f)
                        .coerceIn(0f, (maskContentWidth - 1).toFloat())
                    val x0 = sourceX.toInt()
                    val x1 = (x0 + 1).coerceAtMost(maskContentWidth - 1)
                    val fx = sourceX - x0
                    val top = logits[y0][x0] * (1f - fx) + logits[y0][x1] * fx
                    val bottom = logits[y1][x0] * (1f - fx) + logits[y1][x1] * fx
                    val value = top * (1f - fy) + bottom * fy
                    output[y * outputWidth + x] = if (value > 0f) 0xffffffff.toInt() else 0xff000000.toInt()
                }
            }
            SegmentResult(
                maskBitmap = Bitmap.createBitmap(output, outputWidth, outputHeight, Bitmap.Config.ARGB_8888),
                confidence = scores[bestIndex].coerceIn(0f, 1f),
                processingTimeMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e(TAG, "SAM 2.1 point-prompt segmentation failed", failure)
            null
        } finally {
            decoderResult?.close()
            labelsTensor?.close()
            coordsTensor?.close()
            encoderResult?.close()
            imageTensor?.close()
            resized?.recycle()
        }
    }

    @Synchronized
    fun release() {
        decoderHandle?.close()
        decoderHandle = null
        encoderHandle?.close()
        encoderHandle = null
    }

    fun deleteModel(): Boolean {
        release()
        val encoderRemoved = modelDownloadManager.removeModel(encoderFile)
        val decoderRemoved = modelDownloadManager.removeModel(decoderFile)
        verifiedEncoderLength = -1L
        verifiedEncoderModified = -1L
        verifiedDecoderLength = -1L
        verifiedDecoderModified = -1L
        _modelState.value = TapSegmentModelState.NOT_DOWNLOADED
        _downloadProgress.value = 0f
        return !encoderFile.exists() && !decoderFile.exists()
    }
}
