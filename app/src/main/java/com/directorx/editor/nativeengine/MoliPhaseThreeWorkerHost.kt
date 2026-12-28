package com.directorx.editor.nativeengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.directorx.editor.ai.AiFeatures
import com.directorx.editor.ai.ColorCorrection
import com.directorx.editor.engine.NoiseReductionEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Final MOLI adapters.
 *
 * CHROMA runs the editor's real five-frame histogram auto-colour analysis and
 * returns effect descriptors using the same EffectType/parameter contract as
 * the Media3 render pipeline. It is deliberately non-destructive: applying the
 * descriptors to a project remains an editor transaction, not a hidden export.
 *
 * DENOISE runs measured audio cleanup and publishes a private M4A artifact only
 * when the NoiseReductionEngine confirms a real SNR improvement.
 */
@Singleton
internal class MoliPhaseThreeWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val aiFeatures: AiFeatures,
    private val noiseReduction: NoiseReductionEngine,
) {
    private val appContext = context.applicationContext

    fun availability() = JSONArray()
        .put(capability(
            "CHROMA",
            true,
            "AiFeatures histogram auto-colour and edge-sampled background analysis; auto CHROMA_KEY and grading descriptors"
        ))
        .put(capability(
            "DENOISE",
            true,
            "Still images: bounded edge-preserving bilateral filter; audio: DeepFilterNet 3 or measured spectral-gate fallback"
        ).put("audio_available", noiseReduction.isAvailable()))

    suspend fun execute(codename: String, inputs: JSONObject, onProgress: (Float) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val text = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("$codename requires a non-empty SAF uri")
            val uri = Uri.parse(text)
            require(uri.scheme == "content" || uri.scheme == "file") {
                "$codename accepts only content:// or file:// media URIs"
            }
            when (codename.uppercase()) {
                "CHROMA" -> {
                    when (inputs.optString("mode", "AUTO_COLOR").uppercase()) {
                        "KEY" -> chromaKeyWorkerResult(inputs).also { onProgress(1f) }
                        "AUTO_KEY" -> {
                            onProgress(0.05f)
                            val background = aiFeatures.analyzeBackground(uri)
                            currentCoroutineContext().ensureActive()
                            check(background.confidence >= 0.5f) {
                                "CHROMA could not obtain a reliable edge-background estimate"
                            }
                            val result = chromaKeyWorkerResult(JSONObject()
                                .put("key_r", android.graphics.Color.red(background.backgroundColor) / 255.0)
                                .put("key_g", android.graphics.Color.green(background.backgroundColor) / 255.0)
                                .put("key_b", android.graphics.Color.blue(background.backgroundColor) / 255.0)
                                .put("similarity", background.recommendedSimilarity.toDouble())
                                .put("smoothness", background.recommendedSmoothness.toDouble())
                                .put("spill", background.recommendedSpill.toDouble()))
                            result.put("analysis", "edge_sampled_background_estimate")
                                .put("confidence", background.confidence)
                                .put("detected_green_screen", background.isGreenScreen)
                                .put("detected_blue_screen", background.isBlueScreen)
                            onProgress(1f)
                            result
                        }
                        else -> {
                            onProgress(0.05f)
                            val correction = aiFeatures.autoColorCorrect(uri) { progress ->
                                onProgress((0.05f + progress * 0.9f).coerceIn(0f, 1f))
                            }
                            currentCoroutineContext().ensureActive()
                            check(correction.confidence.isFinite() && correction.confidence >= 0.1f) {
                                "CHROMA could not obtain a reliable colour analysis from the selected media"
                            }
                            val result = chromaWorkerResult(correction)
                            onProgress(1f)
                            result
                        }
                    }
                }
                "DENOISE" -> {
                    if (inputs.optString("media_kind", "AUDIO").equals("IMAGE", ignoreCase = true)) {
                        return@withContext denoiseStillImage(uri, onProgress)
                    }
                    check(noiseReduction.isAvailable()) {
                        "DENOISE audio mode requires the FFmpeg audio decode/encode runtime"
                    }
                    val mode = when (inputs.optString("mode", "MODERATE").uppercase()) {
                        "LIGHT" -> NoiseReductionEngine.NoiseReductionMode.LIGHT
                        "MODERATE" -> NoiseReductionEngine.NoiseReductionMode.MODERATE
                        "AGGRESSIVE" -> NoiseReductionEngine.NoiseReductionMode.AGGRESSIVE
                        "SPECTRAL_GATE" -> NoiseReductionEngine.NoiseReductionMode.SPECTRAL_GATE
                        else -> throw IllegalArgumentException(
                            "DENOISE mode must be LIGHT, MODERATE, AGGRESSIVE or SPECTRAL_GATE"
                        )
                    }
                    val result = noiseReduction.processAudio(uri, mode) {
                        onProgress(it.coerceIn(0f, 1f))
                    }
                    // processAudio publishes its own complete artifact before returning.
                    // Take ownership immediately so cancellation or a rejected outcome
                    // cannot strand that file in filesDir.
                    val source = result.outputFile
                    try {
                        currentCoroutineContext().ensureActive()
                        if (result.outcome == NoiseReductionEngine.NoiseReductionOutcome.NO_OP) {
                            check(source == null) {
                                "DENOISE returned an output file for a no-op result"
                            }
                            return@withContext JSONObject()
                                .put("worker", "DENOISE")
                                .put("outcome", result.outcome.name)
                                .put("mode", mode.name)
                                .put("changed", false)
                                .put("original_snr_db", result.originalSnrDb)
                                .put("processed_snr_db", result.processedSnrDb)
                                .put("improvement_db", result.improvementDb)
                                .put("noise_profile", result.noiseProfile?.type)
                                .put("detail", result.detail)
                        }
                        check(result.outcome == NoiseReductionEngine.NoiseReductionOutcome.APPLIED) {
                            "DENOISE could not complete (${result.outcome}): ${result.detail}"
                        }
                        val sourceFile = source
                            ?: throw IllegalStateException("DENOISE reported APPLIED without an output file")
                        val root = File(appContext.cacheDir, "moli-phase-three")
                        check(root.isDirectory || root.mkdirs()) { "DENOISE output directory is unavailable" }
                        val output = File(root, "denoise-${UUID.randomUUID()}.m4a")
                        val staging = File(root, ".${output.name}.partial")
                        try {
                            FileInputStream(sourceFile).use { input ->
                                FileOutputStream(staging).use { target ->
                                    val buffer = ByteArray(64 * 1024)
                                    var copied = 0L
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        copied += count
                                        check(copied <= MAX_DENOISE_OUTPUT_BYTES) {
                                            "DENOISE output exceeds the 1 GiB publication limit"
                                        }
                                        target.write(buffer, 0, count)
                                    }
                                    target.fd.sync()
                                }
                            }
                            currentCoroutineContext().ensureActive()
                            check(staging.isFile && staging.length() > 0L && staging.renameTo(output)) {
                                "DENOISE could not atomically publish its output"
                            }
                            onProgress(1f)
                            JSONObject()
                                .put("worker", "DENOISE")
                                .put("outcome", result.outcome.name)
                                .put("mode", mode.name)
                                .put("changed", true)
                                .put("output_path", output.canonicalPath)
                                .put("output_bytes", output.length())
                                .put("original_snr_db", result.originalSnrDb)
                                .put("processed_snr_db", result.processedSnrDb)
                                .put("improvement_db", result.improvementDb)
                                .put("noise_profile", result.noiseProfile?.type)
                                .put("detail", result.detail)
                        } catch (failure: Throwable) {
                            staging.delete()
                            output.delete()
                            throw failure
                        }
                    } finally {
                        source?.delete()
                    }
                }
                else -> throw IllegalArgumentException("Unsupported Phase 3 worker: $codename")
            }
        }

    private suspend fun denoiseStillImage(uri: Uri, onProgress: (Float) -> Unit): JSONObject {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IllegalArgumentException("DENOISE could not open the selected image")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "DENOISE input is not a decodable image" }
        var sample = 1
        while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > MAX_IMAGE_PIXELS) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val source = appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IllegalArgumentException("DENOISE could not decode the selected image")
        try {
            val width = source.width
            val height = source.height
            val count = width.toLong() * height
            require(width > 0 && height > 0 && count <= MAX_IMAGE_PIXELS) {
                "DENOISE image exceeds the 8-megapixel processing limit"
            }
            val pixels = IntArray(count.toInt())
            source.getPixels(pixels, 0, width, 0, 0, width, height)
            val outputPixels = IntArray(pixels.size)
            val spatial = intArrayOf(1, 2, 1, 2, 4, 2, 1, 2, 1)
            for (y in 0 until height) {
                currentCoroutineContext().ensureActive()
                for (x in 0 until width) {
                    val center = pixels[y * width + x]
                    val cr = android.graphics.Color.red(center)
                    val cg = android.graphics.Color.green(center)
                    val cb = android.graphics.Color.blue(center)
                    var red = 0.0
                    var green = 0.0
                    var blue = 0.0
                    var weightSum = 0.0
                    var k = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        val sx = (x + dx).coerceIn(0, width - 1)
                        val sy = (y + dy).coerceIn(0, height - 1)
                        val pixel = pixels[sy * width + sx]
                        val pr = android.graphics.Color.red(pixel)
                        val pg = android.graphics.Color.green(pixel)
                        val pb = android.graphics.Color.blue(pixel)
                        val distance = kotlin.math.abs(pr - cr) + kotlin.math.abs(pg - cg) + kotlin.math.abs(pb - cb)
                        val rangeWeight = kotlin.math.exp(-distance / 72.0)
                        val weight = spatial[k++].toDouble() * rangeWeight
                        red += pr * weight
                        green += pg * weight
                        blue += pb * weight
                        weightSum += weight
                    }
                    outputPixels[y * width + x] = android.graphics.Color.argb(
                        android.graphics.Color.alpha(center),
                        (red / weightSum).toInt().coerceIn(0, 255),
                        (green / weightSum).toInt().coerceIn(0, 255),
                        (blue / weightSum).toInt().coerceIn(0, 255),
                    )
                }
                if (y % 16 == 0 || y == height - 1) onProgress((y + 1f) / height)
            }
            currentCoroutineContext().ensureActive()
            val result = Bitmap.createBitmap(outputPixels, width, height, Bitmap.Config.ARGB_8888)
            try {
                // Keep the bitmap under a finally from immediately after
                // allocation: directory creation and file construction can
                // fail before the actual encoder transaction begins.
                val root = File(appContext.cacheDir, "moli-phase-three")
                check(root.isDirectory || root.mkdirs()) { "DENOISE output directory is unavailable" }
                val output = File(root, "denoise-image-${UUID.randomUUID()}.png")
                val staging = File(root, ".${output.name}.partial")
                try {
                    FileOutputStream(staging).use { stream ->
                        check(result.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                            "DENOISE could not encode the processed image"
                        }
                        stream.fd.sync()
                    }
                    currentCoroutineContext().ensureActive()
                    check(staging.isFile && staging.length() > 0L && staging.renameTo(output)) {
                        "DENOISE could not atomically publish the processed image"
                    }
                    onProgress(1f)
                    return JSONObject()
                        .put("worker", "DENOISE")
                        .put("media_kind", "IMAGE")
                        .put("backend", "edge_preserving_bilateral_3x3")
                        .put("changed", true)
                        .put("output_path", output.canonicalPath)
                        .put("output_bytes", output.length())
                        .put("width", width)
                        .put("height", height)
                        .put("source_sample_factor", sample)
                } catch (failure: Throwable) {
                    staging.delete()
                    output.delete()
                    throw failure
                }
            } finally {
                result.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    private companion object {
        const val MAX_DENOISE_OUTPUT_BYTES = 1024L * 1024L * 1024L
        const val MAX_IMAGE_PIXELS = 8L * 1024L * 1024L
    }

    private fun capability(code: String, ready: Boolean, backend: String) = JSONObject()
        .put("codename", code)
        .put("kind", "android_host_adapter")
        .put("registered", true)
        .put("available", ready)
        .put("availability", if (ready) "ready" else "runtime_unavailable")
        .put("backend", backend)
}

internal fun chromaKeyWorkerResult(inputs: JSONObject): JSONObject {
    fun bounded(name: String, default: Double, min: Double, max: Double): Double {
        val value = inputs.optDouble(name, default)
        require(value.isFinite()) { "CHROMA $name must be finite" }
        return value.coerceIn(min, max)
    }
    val keyR = bounded("key_r", 0.0, 0.0, 1.0)
    val keyG = bounded("key_g", 1.0, 0.0, 1.0)
    val keyB = bounded("key_b", 0.0, 0.0, 1.0)
    val similarity = bounded("similarity", 0.4, 0.0, 1.0)
    val smoothness = bounded("smoothness", 0.1, 0.0, 0.5)
    val spill = bounded("spill", 0.1, 0.0, 1.0)
    val effect = JSONObject()
        .put("type", "CHROMA_KEY")
        .put("params", JSONObject()
            .put("keyR", keyR.toFloat())
            .put("keyG", keyG.toFloat())
            .put("keyB", keyB.toFloat())
            .put("similarity", similarity.toFloat())
            .put("smoothness", smoothness.toFloat())
            .put("spill", spill.toFloat()))
    return JSONObject()
        .put("worker", "CHROMA")
        .put("analysis", "explicit_key_color")
        .put("effect_scope", "clip_effect_descriptors")
        .put("renderer", "Media3 EffectBuilder / EffectShaders.chromaKey")
        .put("rendered", false)
        .put("changed", true)
        .put("effects", JSONArray().put(effect))
}

internal fun chromaWorkerResult(correction: ColorCorrection): JSONObject {
    require(correction.confidence.isFinite() && correction.confidence in 0.1f..1f) {
        "CHROMA correction confidence must be finite and at least 0.1"
    }
    fun bounded(value: Float, default: Float, min: Float, max: Float): Float =
        (if (value.isFinite()) value else default).coerceIn(min, max)

    val brightness = bounded(correction.brightness, 0f, -0.5f, 0.5f)
    val contrast = bounded(correction.contrast, 1f, 0f, 2f)
    val saturation = bounded(correction.saturation, 1f, 0.5f, 3f)
    val temperature = bounded(correction.temperature, 0f, -1f, 1f)
    val effects = JSONArray()
    if (kotlin.math.abs(brightness) > 0.02f) {
        effects.put(JSONObject().put("type", "BRIGHTNESS")
            .put("params", JSONObject().put("value", brightness)))
    }
    if (kotlin.math.abs(contrast - 1f) > 0.05f) {
        effects.put(JSONObject().put("type", "CONTRAST")
            .put("params", JSONObject().put("value", contrast)))
    }
    if (kotlin.math.abs(saturation - 1f) > 0.05f) {
        effects.put(JSONObject().put("type", "SATURATION")
            .put("params", JSONObject().put("value", saturation)))
    }
    if (kotlin.math.abs(temperature) > 0.05f) {
        effects.put(JSONObject().put("type", "TEMPERATURE")
            .put("params", JSONObject().put("value", temperature)))
    }
    return JSONObject()
        .put("worker", "CHROMA")
        .put("analysis", "five_frame_rgb_histogram")
        .put("confidence", correction.confidence.coerceIn(0f, 1f))
        .put("effect_scope", "clip_effect_descriptors")
        .put("renderer", "Media3 EffectBuilder")
        .put("rendered", false)
        .put("changed", effects.length() > 0)
        .put("effects", effects)
}
