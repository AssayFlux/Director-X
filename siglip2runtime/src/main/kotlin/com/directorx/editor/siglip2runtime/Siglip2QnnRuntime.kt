package com.directorx.editor.siglip2runtime

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtHardwareDevice.OrtHardwareDeviceType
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import java.security.MessageDigest
import kotlin.math.sqrt
import ai.onnxruntime.Siglip2Uint16TensorBridge

/**
 * Qualcomm QNN and tokenizer code isolated in a Play on-demand feature.
 * This class only opens the pinned Qualcomm model contract; it does not fall
 * back to CPU when QNN is unavailable.
 */
object Siglip2QnnRuntime {
    private const val IMAGE_SIZE = 224
    private const val MAX_SOURCE_DIMENSION = 8_192
    private const val MAX_SOURCE_PIXELS = 16_000_000L
    private const val TOKEN_LENGTH = 64
    private const val EMBEDDING_SIZE = 768
    private const val IMAGE_OUTPUT_SCALE = 0.00001181508561291638f
    private const val IMAGE_OUTPUT_ZERO_POINT = 17120
    private const val TEXT_OUTPUT_SCALE = 0.000016052885136682545f
    private const val TEXT_OUTPUT_ZERO_POINT = 42156
    private const val PIL_BILINEAR_FIXTURE_SHA256 = "d04fcdea91e55d6be63e78251bc1de75cd93bcd6ad6ddb41914a2beb04c279e0"

    @Volatile private var registeredEnvironment: OrtEnvironment? = null
    @Volatile private var imageSession: OrtSession? = null
    @Volatile private var textSession: OrtSession? = null
    @Volatile private var activeModelRoot: String? = null
    // Keep successful package verification across session teardown/reopen cycles.
    // Every package replacement/removal and explicit self-test invalidates this cache.
    @Volatile private var verifiedModelRoot: String? = null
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
            if (qnnHtpDevices(environment).isNotEmpty()) {
                "QNN_PROVIDER_READY"
            } else {
                "QNN_NPU_DEVICE_UNAVAILABLE"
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
            // Hash the 1.5 GB package once per verified install/process,
            // not once per inference after MADAM closes and reopens sessions.
            if (verifiedModelRoot != root.path) {
                verifyModelFiles(root)
                verifiedModelRoot = root.path
            }
            closeSessions()
            val environment = OrtEnvironment.getEnvironment()
            registerQnn(environment)
            val devices = qnnHtpDevices(environment)
            require(devices.isNotEmpty()) {
                "No Qualcomm QNN HTP NPU device is exposed by this phone"
            }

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
        val pixels = resizeBilinearRgb(bitmap, IMAGE_SIZE, IMAGE_SIZE)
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

    /** Compare Android DJL output with the eight pinned SentencePiece/tokenizers parity vectors. */
    @JvmStatic
    fun validateTokenizerParity(tokenizerPath: String): String {
        val vectors = listOf(
            "a photo of a cat" to intArrayOf(235250, 2686, 576, 476, 4401, 1),
            "A RED CAR on a road" to intArrayOf(235250, 3118, 1226, 611, 476, 4376, 1),
            "a person riding a bicycle" to intArrayOf(235250, 1552, 19930, 476, 34334, 1),
            "বাংলা ভাষা" to intArrayOf(180635, 238370, 60648, 81598, 235976, 238592, 235976, 1),
            "नमस्ते दुनिया" to intArrayOf(235530, 235579, 45884, 235483, 211586, 1),
            "こんにちは 世界" to intArrayOf(32789, 40642, 1),
            "🎬 video editing" to intArrayOf(244290, 3569, 24640, 1),
            "café déjà vu" to intArrayOf(81453, 24112, 13550, 1),
        )
        vectors.forEach { (input, expectedPrefix) ->
            val expected = IntArray(TOKEN_LENGTH)
            expectedPrefix.copyInto(expected)
            val actual = encodeText(tokenizerPath, input)
            require(actual.contentEquals(expected)) {
                "DJL tokenizer parity failed for input: $input"
            }
        }
        return "TOKENIZER_PARITY_OK"
    }

    /** Uses the pinned local tokenizer only; the tokenizer JSON contains the lowercase normalizer. */
    @JvmStatic
    @Synchronized
    fun encodeText(tokenizerPath: String, text: String): IntArray {
        System.setProperty("ai.djl.offline", "true")
        System.setProperty("OPT_OUT_TRACKING", "true")
        require(File(tokenizerPath).isFile) { "Pinned SigLIP2 tokenizer JSON is missing" }
        val tokenizer = if (cachedTokenizerPath == tokenizerPath && cachedTokenizer != null) {
            cachedTokenizer
        } else {
            runCatching { cachedTokenizer?.close() }
            verifyPinnedFile(File(tokenizerPath), TOKENIZER_BYTES, TOKENIZER_SHA256)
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
    fun invalidateModelVerification() {
        verifiedModelRoot = null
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

    private fun qnnHtpDevices(environment: OrtEnvironment): List<ai.onnxruntime.OrtEpDevice> =
        environment.epDevices.filter { device ->
            device.epName == getQnnPluginEpName() &&
                device.device.type == OrtHardwareDeviceType.NPU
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

    /** Verify the exact RGB resize path against a pinned Pillow BILINEAR fixture. */
    @JvmStatic
    fun validatePreprocessingParity(): String {
        val fixture = Bitmap.createBitmap(7, 5, Bitmap.Config.ARGB_8888)
        try {
            val pixels = IntArray(7 * 5) { index ->
                val x = index % 7
                val y = index / 7
                val red = (x * 37 + y * 11) and 0xff
                val green = (x * 17 + y * 53) and 0xff
                val blue = (x * 71 + y * 29) and 0xff
                (0xff shl 24) or (red shl 16) or (green shl 8) or blue
            }
            fixture.setPixels(pixels, 0, 7, 0, 0, 7, 5)
            val resized = resizeBilinearRgb(fixture, IMAGE_SIZE, IMAGE_SIZE)
            val rgb = ByteArray(resized.size * 3)
            var offset = 0
            resized.forEach { pixel ->
                rgb[offset++] = ((pixel ushr 16) and 0xff).toByte()
                rgb[offset++] = ((pixel ushr 8) and 0xff).toByte()
                rgb[offset++] = (pixel and 0xff).toByte()
            }
            val actual = MessageDigest.getInstance("SHA-256").digest(rgb).toHex()
            check(actual == PIL_BILINEAR_FIXTURE_SHA256) {
                "SigLIP2 bilinear preprocessing differs from the pinned Pillow fixture: $actual"
            }
            return "PREPROCESSING_PARITY_OK"
        } finally {
            fixture.recycle()
        }
    }

    /**
     * Hugging Face SiglipImageProcessor uses resample=2 (Pillow BILINEAR).
     * The triangle filter is widened during downsampling and applied in two
     * passes, matching Pillow's separable resampler and avoiding aliasing.
     */
    private fun resizeBilinearRgb(source: Bitmap, width: Int, height: Int): IntArray {
        val bitmap = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
                ?: error("Could not create a CPU-readable image for SigLIP2")
        } else source
        try {
            val sourceWidth = bitmap.width
            val sourceHeight = bitmap.height
            require(
                sourceWidth in 1..MAX_SOURCE_DIMENSION &&
                    sourceHeight in 1..MAX_SOURCE_DIMENSION &&
                    sourceWidth.toLong() * sourceHeight <= MAX_SOURCE_PIXELS
            ) { "Image dimensions exceed the safe SigLIP2 preprocessing limit" }
            val horizontalWeights = bilinearContributions(sourceWidth, width)
            val verticalWeights = bilinearContributions(sourceHeight, height)
            val horizontal = IntArray(sourceHeight * width)
            // Read bounded row batches instead of materializing a second full-size
            // ARGB image; preserve the same horizontal-then-vertical Pillow filter.
            val rowsPerBatch = minOf(64, sourceHeight)
            val sourceRows = IntArray(sourceWidth * rowsPerBatch)
            var batchStart = 0
            while (batchStart < sourceHeight) {
                val rowsInBatch = minOf(rowsPerBatch, sourceHeight - batchStart)
                bitmap.getPixels(sourceRows, 0, sourceWidth, 0, batchStart, sourceWidth, rowsInBatch)
                for (localY in 0 until rowsInBatch) {
                    val y = batchStart + localY
                    val sourceRowOffset = localY * sourceWidth
                    val outputRowOffset = y * width
                    for (x in 0 until width) {
                        val contribution = horizontalWeights[x]
                        var red = 0.0
                        var green = 0.0
                        var blue = 0.0
                        for (index in contribution.indices.indices) {
                            val pixel = sourceRows[sourceRowOffset + contribution.indices[index]]
                            val weight = contribution.weights[index]
                            red += ((pixel ushr 16) and 0xff) * weight
                            green += ((pixel ushr 8) and 0xff) * weight
                            blue += (pixel and 0xff) * weight
                        }
                        val r = red.roundToInt().coerceIn(0, 255)
                        val g = green.roundToInt().coerceIn(0, 255)
                        val b = blue.roundToInt().coerceIn(0, 255)
                        horizontal[outputRowOffset + x] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                batchStart += rowsInBatch
            }
            val result = IntArray(width * height)
            for (y in 0 until height) {
                val contribution = verticalWeights[y]
                for (x in 0 until width) {
                    var red = 0.0
                    var green = 0.0
                    var blue = 0.0
                    for (index in contribution.indices.indices) {
                        val pixel = horizontal[contribution.indices[index] * width + x]
                        val weight = contribution.weights[index]
                        red += ((pixel ushr 16) and 0xff) * weight
                        green += ((pixel ushr 8) and 0xff) * weight
                        blue += (pixel and 0xff) * weight
                    }
                    val r = red.roundToInt().coerceIn(0, 255)
                    val g = green.roundToInt().coerceIn(0, 255)
                    val b = blue.roundToInt().coerceIn(0, 255)
                    result[y * width + x] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return result
        } finally {
            if (bitmap !== source) bitmap.recycle()
        }
    }

    private data class AxisContribution(val indices: IntArray, val weights: DoubleArray)

    private fun bilinearContributions(sourceSize: Int, destinationSize: Int): Array<AxisContribution> {
        val scale = sourceSize.toDouble() / destinationSize
        val filterScale = maxOf(1.0, scale)
        return Array(destinationSize) { outputIndex ->
            val center = (outputIndex + 0.5) * scale - 0.5
            val first = ceil(center - filterScale).toInt()
            val last = floor(center + filterScale).toInt()
            val indices = ArrayList<Int>(last - first + 1)
            val weights = ArrayList<Double>(last - first + 1)
            var total = 0.0
            for (sourceIndex in first..last) {
                val weight = (1.0 - abs((center - sourceIndex) / filterScale)).coerceAtLeast(0.0) / filterScale
                if (weight > 0.0) {
                    indices += sourceIndex.coerceIn(0, sourceSize - 1)
                    weights += weight
                    total += weight
                }
            }
            require(total > 0.0) { "Invalid SigLIP2 image resize contribution" }
            AxisContribution(
                indices.toIntArray(),
                DoubleArray(weights.size) { index -> weights[index] / total },
            )
        }
    }

    private data class ExpectedModelFile(val bytes: Long, val sha256: String)

    private val EXPECTED_MODEL_FILES = linkedMapOf(
        "siglip2-onnx-w8a16/metadata.json" to ExpectedModelFile(
            2_240L,
            "710b3d1dcf69fc39df2cc6994248a9d9e2422afb3aad17a9a09fc6b4aef59094",
        ),
        "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.data" to ExpectedModelFile(
            370_242_048L,
            "a42d1d3a7d24ce3edfdb1be41f5c17a3e3a699560ee1914c213c8cdbf1a7c912",
        ),
        "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.onnx" to ExpectedModelFile(
            278_353L,
            "3d5860b2f6cc26bd74b80775190bab1c2ff7433f41cb9d30a5f5d26fe4903308",
        ),
        "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.onnx" to ExpectedModelFile(
            256_814L,
            "a9187b77822b62ea38a8337b81230b94e990159adfd9f2f6b804425405764cf5",
        ),
        "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.data" to ExpectedModelFile(
            1_130_210_304L,
            "bfa3ac408ceff8870b2ae51a390958f2df8f6c66a54c08a7c4d4119469c36175",
        ),
    )
    private const val TOKENIZER_BYTES = 34_363_039L
    private const val TOKENIZER_SHA256 = "cb9140fae3ac5122c972d37adf83e1248471a38147ad76f8215c8872c6fd8322"

    private fun verifyModelFiles(root: File) {
        val canonicalRoot = root.canonicalFile
        EXPECTED_MODEL_FILES.forEach { (relativePath, expected) ->
            val file = File(canonicalRoot, relativePath).canonicalFile
            require(file.path.startsWith(canonicalRoot.path + File.separator)) {
                "SigLIP2 model path escaped its verified package directory"
            }
            verifyPinnedFile(file, expected.bytes, expected.sha256)
        }
    }

    private fun verifyPinnedFile(file: File, expectedBytes: Long, expectedSha256: String) {
        require(file.isFile && file.length() == expectedBytes) {
            "SigLIP2 integrity check failed for ${file.name}: unexpected file size"
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1024 * 1024).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        require(digest.digest().toHex().equals(expectedSha256, ignoreCase = true)) {
            "SigLIP2 SHA-256 verification failed for ${file.name}"
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun isQualcommSoc(): Boolean =
        Build.SOC_MANUFACTURER.equals("QTI", true) ||
            Build.SOC_MANUFACTURER.equals("Qualcomm", true)
}
