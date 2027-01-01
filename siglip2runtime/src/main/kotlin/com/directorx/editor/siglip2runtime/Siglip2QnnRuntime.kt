package com.directorx.editor.siglip2runtime

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.qnnpluginep.getEpName as getQnnPluginEpName
import ai.onnxruntime.qnnpluginep.getLibraryPath as getQnnPluginEpLibraryPath
import android.graphics.Bitmap
import android.os.Build
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.nio.file.Paths
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import ai.onnxruntime.Siglip2Uint16TensorBridge

/**
 * Qualcomm QNN and tokenizer code isolated in a Play on-demand feature.
 * This class only opens the pinned Qualcomm model contract; it does not fall
 * back to CPU when QNN is unavailable.
 */
object Siglip2QnnRuntime {
    private const val IMAGE_SIZE = 224
    private const val TOKEN_LENGTH = 64
    private const val EMBEDDING_SIZE = 768
    private const val IMAGE_OUTPUT_SCALE = 0.00001181508561291638f
    private const val IMAGE_OUTPUT_ZERO_POINT = 17120
    private const val TEXT_OUTPUT_SCALE = 0.000016052885136682545f
    private const val TEXT_OUTPUT_ZERO_POINT = 42156

    @Volatile private var registeredEnvironment: OrtEnvironment? = null
    @Volatile private var imageSession: OrtSession? = null
    @Volatile private var textSession: OrtSession? = null
    @Volatile private var activeModelRoot: String? = null
    @Volatile private var cachedTokenizerPath: String? = null
    @Volatile private var cachedTokenizer: HuggingFaceTokenizer? = null

    @JvmStatic
    @Synchronized
    fun probe(): String {
        if (Build.VERSION.SDK_INT < 31) return "UNSUPPORTED_ANDROID_VERSION"
        if (!isQualcommSoc()) return "UNSUPPORTED_SOC"
        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) return "UNSUPPORTED_ABI"
        return runCatching {
            val environment = OrtEnvironment.getEnvironment()
            registerQnn(environment)
            if (environment.epDevices.any { it.epName == getQnnPluginEpName() }) {
                "QNN_PROVIDER_READY"
            } else {
                "QNN_PROVIDER_UNAVAILABLE"
            }
        }.getOrElse { "QNN_PROVIDER_ERROR:${it.javaClass.simpleName}" }
    }

    /** Load and validate both external-data ONNX graphs on the QNN HTP backend. */
    @JvmStatic
    @Synchronized
    fun openModel(modelRoot: String): String {
        if (!isQualcommSoc() || Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) {
            return "UNSUPPORTED_DEVICE"
        }
        return runCatching {
            val root = File(modelRoot).canonicalFile
            val imageModel = File(root, "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.onnx")
            val textModel = File(root, "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.onnx")
            val imageData = File(root, "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.data")
            val textData = File(root, "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.data")
            require(imageModel.isFile && imageData.isFile && textModel.isFile && textData.isFile) {
                "Verified SigLIP2 ONNX graph files are incomplete"
            }
            if (activeModelRoot == root.path && imageSession != null && textSession != null) {
                return "MODEL_READY"
            }
            closeSessions()
            val environment = OrtEnvironment.getEnvironment()
            registerQnn(environment)
            val devices = environment.epDevices.filter { it.epName == getQnnPluginEpName() }
            require(devices.isNotEmpty()) { "No Qualcomm QNN execution device is exposed by this phone" }

            val imageOptions = qnnSessionOptions(devices)
            val textOptions = qnnSessionOptions(devices)
            val nextImage = try {
                environment.createSession(imageModel.absolutePath, imageOptions)
            } finally {
                imageOptions.close()
            }
            val nextText = try {
                environment.createSession(textModel.absolutePath, textOptions)
            } catch (failure: Throwable) {
                nextImage.close()
                throw failure
            } finally {
                textOptions.close()
            }
            try {
                validateImageSession(nextImage)
                validateTextSession(nextText)
                imageSession = nextImage
                textSession = nextText
                activeModelRoot = root.path
                "MODEL_READY"
            } catch (failure: Throwable) {
                nextImage.close()
                nextText.close()
                throw failure
            }
        }.getOrElse { "MODEL_OPEN_ERROR:${it.message ?: it.javaClass.simpleName}" }
    }

    /** Returns a unit-normalized 768-dimensional image embedding. */
    @JvmStatic
    @Synchronized
    fun embedImage(modelRoot: String, bitmap: Bitmap): FloatArray {
        val session = requireImageSession(modelRoot)
        val pixels = resizeBicubicRgb(bitmap, IMAGE_SIZE, IMAGE_SIZE)
        val input = ByteBuffer.allocateDirect(IMAGE_SIZE * IMAGE_SIZE * 3 * 2)
            .order(ByteOrder.nativeOrder())
        val shorts = input.asShortBuffer()
        val plane = IMAGE_SIZE * IMAGE_SIZE
        for (channel in 0..2) {
            for (index in 0 until plane) {
                val color = pixels[index]
                val value = when (channel) {
                    0 -> (color ushr 16) and 0xff
                    1 -> (color ushr 8) and 0xff
                    else -> color and 0xff
                }
                // Qualcomm's graph input is UINT16 [0,1], scale=1/65535.
                shorts.put((value * 257).toShort())
            }
        }
        input.position(0)
        val tensor = Siglip2Uint16TensorBridge.create(
            OrtEnvironment.getEnvironment(),
            input,
            longArrayOf(1, 3, IMAGE_SIZE.toLong(), IMAGE_SIZE.toLong()),
        )
        return runImage(session, tensor)
    }

    /** Returns a unit-normalized 768-dimensional text embedding. */
    @JvmStatic
    @Synchronized
    fun embedText(modelRoot: String, tokenizerJson: String, text: String): FloatArray {
        val session = requireTextSession(modelRoot)
        require(text.isNotBlank()) { "Text query cannot be blank" }
        val ids = encodeText(tokenizerJson, text)
        require(ids.size == TOKEN_LENGTH) { "SigLIP2 tokenizer returned ${ids.size} tokens, expected 64" }
        val tensor = OnnxTensor.createTensor(
            OrtEnvironment.getEnvironment(),
            IntBuffer.wrap(ids),
            longArrayOf(1, TOKEN_LENGTH.toLong()),
        )
        return runText(session, tensor)
    }

    /** Cosine similarity in [-1,1] between the selected frame and a text query. */
    @JvmStatic
    @Synchronized
    fun similarity(modelRoot: String, tokenizerJson: String, bitmap: Bitmap, text: String): Float {
        val image = embedImage(modelRoot, bitmap)
        val query = embedText(modelRoot, tokenizerJson, text)
        var dot = 0f
        for (index in 0 until EMBEDDING_SIZE) dot += image[index] * query[index]
        return dot.coerceIn(-1f, 1f)
    }

    /** Compute one image embedding and rank up to 32 text prompts against it. */
    @JvmStatic
    @Synchronized
    fun rankTextQueries(
        modelRoot: String,
        tokenizerJson: String,
        bitmap: Bitmap,
        queries: Array<String>,
    ): FloatArray {
        require(queries.isNotEmpty() && queries.size <= 32) { "SigLIP2 accepts 1..32 text queries" }
        val image = embedImage(modelRoot, bitmap)
        return FloatArray(queries.size) { queryIndex ->
            val text = embedText(modelRoot, tokenizerJson, queries[queryIndex])
            var dot = 0f
            for (index in 0 until EMBEDDING_SIZE) dot += image[index] * text[index]
            dot.coerceIn(-1f, 1f)
        }
    }

    /** Uses the pinned local tokenizer only; the tokenizer JSON contains the lowercase normalizer. */
    @JvmStatic
    @Synchronized
    fun encodeText(tokenizerPath: String, text: String): IntArray {
        System.setProperty("ai.djl.offline", "true")
        System.setProperty("OPT_OUT_TRACKING", "true")
        require(File(tokenizerPath).isFile) { "Pinned SigLIP2 tokenizer JSON is missing" }
        val tokenizer = if (cachedTokenizerPath == tokenizerPath) {
            cachedTokenizer
        } else {
            runCatching { cachedTokenizer?.close() }
            HuggingFaceTokenizer.builder()
                .optTokenizerPath(Paths.get(tokenizerPath))
                .optAddSpecialTokens(true)
                .optTruncateFirstOnly()
                .optPadToMaxLength()
                .optMaxLength(TOKEN_LENGTH)
                .build()
                .also {
                    cachedTokenizer = it
                    cachedTokenizerPath = tokenizerPath
                }
        } ?: error("Could not initialize the pinned SigLIP2 tokenizer")
        val ids = tokenizer.encode(text).ids
        require(ids.size == TOKEN_LENGTH) {
            "SigLIP2 tokenizer must return exactly 64 tokens; got ${ids.size}"
        }
        return IntArray(ids.size) { index -> Math.toIntExact(ids[index]) }
    }

    @JvmStatic
    @Synchronized
    fun closeSessions() {
        runCatching { imageSession?.close() }
        runCatching { textSession?.close() }
        imageSession = null
        textSession = null
        activeModelRoot = null
        runCatching { cachedTokenizer?.close() }
        cachedTokenizer = null
        cachedTokenizerPath = null
        registeredEnvironment?.let { environment ->
            runCatching { environment.unregisterExecutionProviderLibrary(getQnnPluginEpName()) }
        }
        registeredEnvironment = null
    }

    private fun requireImageSession(modelRoot: String): OrtSession {
        imageSession?.let { return it }
        val result = openModel(modelRoot)
        check(result == "MODEL_READY") { result }
        return requireNotNull(imageSession) { "SigLIP2 image session was not created" }
    }

    private fun requireTextSession(modelRoot: String): OrtSession {
        textSession?.let { return it }
        val result = openModel(modelRoot)
        check(result == "MODEL_READY") { result }
        return requireNotNull(textSession) { "SigLIP2 text session was not created" }
    }

    private fun registerQnn(environment: OrtEnvironment) {
        if (registeredEnvironment !== environment) {
            environment.registerExecutionProviderLibrary(
                getQnnPluginEpName(),
                getQnnPluginEpLibraryPath(),
            )
            registeredEnvironment = environment
        }
    }

    private fun qnnSessionOptions(devices: List<ai.onnxruntime.OrtEpDevice>): OrtSession.SessionOptions {
        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(1)
        options.addExecutionProvider(devices, mapOf("backend_type" to "htp"))
        options.addConfigEntry("session.disable_cpu_ep_fallback", "1")
        return options
    }

    private fun validateImageSession(session: OrtSession) {
        require(session.inputNames == setOf("image") && session.outputNames == setOf("image_embeds")) {
            "Unexpected SigLIP2 image graph input/output names"
        }
        val input = session.inputInfo.getValue("image").info as ai.onnxruntime.TensorInfo
        val output = session.outputInfo.getValue("image_embeds").info as ai.onnxruntime.TensorInfo
        require(input.onnxType == ai.onnxruntime.TensorInfo.OnnxTensorType.ONNX_TENSOR_ELEMENT_DATA_TYPE_UINT16 &&
            input.shape.contentEquals(longArrayOf(1, 3, 224, 224))) { "SigLIP2 image input tensor contract mismatch" }
        require(output.onnxType == ai.onnxruntime.TensorInfo.OnnxTensorType.ONNX_TENSOR_ELEMENT_DATA_TYPE_UINT16 &&
            output.shape.contentEquals(longArrayOf(1, EMBEDDING_SIZE.toLong()))) { "SigLIP2 image output tensor contract mismatch" }
    }

    private fun validateTextSession(session: OrtSession) {
        require(session.inputNames == setOf("input_ids") && session.outputNames == setOf("text_embeds")) {
            "Unexpected SigLIP2 text graph input/output names"
        }
        val input = session.inputInfo.getValue("input_ids").info as ai.onnxruntime.TensorInfo
        val output = session.outputInfo.getValue("text_embeds").info as ai.onnxruntime.TensorInfo
        require(input.onnxType == ai.onnxruntime.TensorInfo.OnnxTensorType.ONNX_TENSOR_ELEMENT_DATA_TYPE_INT32 &&
            input.shape.contentEquals(longArrayOf(1, TOKEN_LENGTH.toLong()))) { "SigLIP2 text input tensor contract mismatch" }
        require(output.onnxType == ai.onnxruntime.TensorInfo.OnnxTensorType.ONNX_TENSOR_ELEMENT_DATA_TYPE_UINT16 &&
            output.shape.contentEquals(longArrayOf(1, EMBEDDING_SIZE.toLong()))) { "SigLIP2 text output tensor contract mismatch" }
    }

    private fun runImage(session: OrtSession, tensor: OnnxTensor): FloatArray {
        tensor.use { input ->
            session.run(mapOf("image" to input)).use { result ->
                val output = result[0] as OnnxTensor
                val raw = requireNotNull(output.shortBuffer) { "Image embedding output is not a UINT16 tensor" }
                require(raw.remaining() == EMBEDDING_SIZE) { "Image embedding output length mismatch" }
                return dequantizeAndNormalize(raw, IMAGE_OUTPUT_SCALE, IMAGE_OUTPUT_ZERO_POINT)
            }
        }
    }

    private fun runText(session: OrtSession, tensor: OnnxTensor): FloatArray {
        tensor.use { input ->
            session.run(mapOf("input_ids" to input)).use { result ->
                val output = result[0] as OnnxTensor
                val raw = requireNotNull(output.shortBuffer) { "Text embedding output is not a UINT16 tensor" }
                require(raw.remaining() == EMBEDDING_SIZE) { "Text embedding output length mismatch" }
                return dequantizeAndNormalize(raw, TEXT_OUTPUT_SCALE, TEXT_OUTPUT_ZERO_POINT)
            }
        }
    }

    private fun dequantizeAndNormalize(
        source: java.nio.ShortBuffer,
        scale: Float,
        zeroPoint: Int,
    ): FloatArray {
        val output = FloatArray(EMBEDDING_SIZE)
        var normSquared = 0f
        for (index in 0 until EMBEDDING_SIZE) {
            val unsigned = source.get(index).toInt() and 0xffff
            val value = (unsigned - zeroPoint) * scale
            output[index] = value
            normSquared += value * value
        }
        val norm = sqrt(normSquared)
        require(norm > 0f && norm.isFinite()) { "SigLIP2 returned an invalid embedding norm" }
        for (index in output.indices) output[index] /= norm
        return output
    }

    /**
     * Pillow-compatible bicubic resize (Keys a=-0.5), then RGB channel extraction.
     * The output is 8-bit RGB, rescaled to [0,1] by the UINT16 1/65535 input encoding.
     */
    private fun resizeBicubicRgb(source: Bitmap, width: Int, height: Int): IntArray {
        val bitmap = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
                ?: error("Could not create a CPU-readable image for SigLIP2")
        } else source
        val sourceWidth = bitmap.width
        val sourceHeight = bitmap.height
        require(sourceWidth > 0 && sourceHeight > 0) { "Image dimensions must be positive" }
        val sourcePixels = IntArray(sourceWidth * sourceHeight)
        bitmap.getPixels(sourcePixels, 0, sourceWidth, 0, 0, sourceWidth, sourceHeight)
        val result = IntArray(width * height)
        val scaleX = sourceWidth.toDouble() / width
        val scaleY = sourceHeight.toDouble() / height
        for (y in 0 until height) {
            val sourceY = (y + 0.5) * scaleY - 0.5
            val baseY = floor(sourceY).toInt()
            val wy = DoubleArray(4) { offset -> cubicWeight(sourceY - (baseY + offset - 1)) }
            for (x in 0 until width) {
                val sourceX = (x + 0.5) * scaleX - 0.5
                val baseX = floor(sourceX).toInt()
                val wx = DoubleArray(4) { offset -> cubicWeight(sourceX - (baseX + offset - 1)) }
                var red = 0.0
                var green = 0.0
                var blue = 0.0
                for (ky in 0..3) {
                    val sy = (baseY + ky - 1).coerceIn(0, sourceHeight - 1)
                    for (kx in 0..3) {
                        val sx = (baseX + kx - 1).coerceIn(0, sourceWidth - 1)
                        val pixel = sourcePixels[sy * sourceWidth + sx]
                        val weight = wx[kx] * wy[ky]
                        red += ((pixel ushr 16) and 0xff) * weight
                        green += ((pixel ushr 8) and 0xff) * weight
                        blue += (pixel and 0xff) * weight
                    }
                }
                val r = red.roundToInt().coerceIn(0, 255)
                val g = green.roundToInt().coerceIn(0, 255)
                val b = blue.roundToInt().coerceIn(0, 255)
                result[y * width + x] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        if (bitmap !== source) bitmap.recycle()
        return result
    }

    private fun cubicWeight(distance: Double): Double {
        val x = abs(distance)
        val a = -0.5
        return when {
            x <= 1.0 -> (a + 2.0) * x * x * x - (a + 3.0) * x * x + 1.0
            x < 2.0 -> a * x * x * x - 5.0 * a * x * x + 8.0 * a * x - 4.0 * a
            else -> 0.0
        }
    }

    private fun isQualcommSoc(): Boolean =
        Build.SOC_MANUFACTURER.equals("QTI", true) ||
            Build.SOC_MANUFACTURER.equals("Qualcomm", true)
}
