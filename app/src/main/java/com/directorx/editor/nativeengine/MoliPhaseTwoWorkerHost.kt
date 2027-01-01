package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import com.directorx.editor.ai.AiFeatures
import com.directorx.editor.ai.GraniteEditModel
import com.directorx.editor.ai.TrackingRegion
import com.directorx.editor.engine.FrameInterpolationEngine
import com.directorx.editor.engine.FrameInterpolationModelState
import com.directorx.editor.engine.StabilizationEngine
import com.directorx.editor.engine.UpscaleEngine
import com.directorx.editor.engine.UpscaleModelState
import com.directorx.editor.engine.billing.EntitlementFeature
import com.directorx.editor.engine.billing.EntitlementStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android-hosted Phase 2 workers. JNI-registered C++ Tool adapters dispatch
 * native MOLI plan steps into the app's existing on-device engines.
 */
@Singleton
internal class MoliPhaseTwoWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val tracking: StabilizationEngine,
    private val aiFeatures: AiFeatures,
    private val interpolation: FrameInterpolationEngine,
    private val upscale: UpscaleEngine,
    private val graniteEditModel: GraniteEditModel,
    private val entitlementStore: EntitlementStore,
) {
    private val appContext = context.applicationContext

    suspend fun availability(): JSONArray = withContext(Dispatchers.IO) {
        JSONArray()
            .put(capability("TRACK", true, "Android object-region template matching and sparse-motion stabilization analysis"))
            .put(capability("SCENE", true, "Bounded low-resolution MediaMetadataRetriever frame-difference analysis"))
            .put(capability("BEAT", true, "BeatDetectionEngine spectral-flux onset analysis"))
            .put(capability("GRANITE_EDIT", graniteEditModel.isInstalled() &&
                entitlementStore.snapshot.value.allows(EntitlementFeature.PRO_AI),
                "Granite 3.3 2B GGUF through llama.cpp CPU; checksum-verified local model required"))
            .put(capability(
                "FLOW",
                interpolation.verifyModel() && interpolation.modelState.value == FrameInterpolationModelState.READY,
                "RIFE 4.9 ONNX; checksum-verified model required"
            ))
            .put(capability(
                "UPSCALE",
                upscale.verifyModel() && upscale.modelState.value == UpscaleModelState.READY,
                "Real-ESRGAN x4plus ONNX; checksum-verified model required"
            ))
    }

    suspend fun execute(
        codename: String,
        inputs: JSONObject,
        onProgress: (Float) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        val normalizedCode = codename.uppercase()
        val source = if (normalizedCode == "GRANITE_EDIT") {
            Uri.EMPTY
        } else {
            val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("$codename requires a non-empty SAF uri")
            Uri.parse(uriText).also { uri ->
                require(uri.scheme == "content" || uri.scheme == "file") {
                    "$codename accepts only content:// or file:// media URIs"
                }
            }
        }
        when (normalizedCode) {
            "GRANITE_EDIT" -> {
                check(entitlementStore.snapshot.value.allows(EntitlementFeature.PRO_AI)) {
                    "Granite 3.3 AI editing planner requires Pro."
                }
                val prompt = inputs.optString("prompt")
                require(prompt.isNotBlank() && prompt.length <= 80_000) {
                    "GRANITE_EDIT requires a bounded structured planning prompt"
                }
                val maxTokens = inputs.optInt("max_tokens", 1_536).coerceIn(64, 2_048)
                val rawPlan = graniteEditModel.generateJson(
                    prompt,
                    maxTokens,
                    onProgress = { onProgress(it.coerceIn(0f, 1f)) },
                )
                onProgress(1f)
                JSONObject().put("worker", "GRANITE_EDIT").put("raw_plan", rawPlan)
            }
            "TRACK" -> {
                if (inputs.optString("mode", "STABILIZE").equals("OBJECT", ignoreCase = true)) {
                    val startMs = inputs.optLong("start_ms", 0L)
                    val endMs = inputs.optLong("end_ms", -1L)
                    val stepMs = inputs.optLong("step_ms", 100L)
                    require(startMs >= 0L && endMs > startMs && endMs - startMs <= 86_400_000L) {
                        "TRACK object mode requires a valid range within 24 hours"
                    }
                    require(stepMs in 33L..5_000L) { "TRACK step_ms must be within 33..5000 ms" }
                    val region = TrackingRegion(
                        centerX = inputs.optDouble("center_x", 0.5).toFloat(),
                        centerY = inputs.optDouble("center_y", 0.5).toFloat(),
                        width = inputs.optDouble("region_width", 0.2).toFloat(),
                        height = inputs.optDouble("region_height", 0.2).toFloat(),
                    )
                    require(region.centerX.isFinite() && region.centerX in 0f..1f &&
                        region.centerY.isFinite() && region.centerY in 0f..1f &&
                        region.width.isFinite() && region.width in 0.02f..1f &&
                        region.height.isFinite() && region.height in 0.02f..1f) {
                        "TRACK object region must use normalized coordinates in supported bounds"
                    }
                    val tracked = aiFeatures.trackMotion(
                        source, region, startMs, endMs, stepMs,
                        onProgress = { onProgress(it.coerceIn(0f, 1f)) },
                    )
                    currentCoroutineContext().ensureActive()
                    check(tracked.isNotEmpty()) { "TRACK could not follow the selected object in the requested range" }
                    val keyframes = JSONArray()
                    tracked.forEach { item ->
                        keyframes.put(JSONObject()
                            .put("timestamp_ms", item.timestampMs)
                            .put("center_x", item.region.centerX)
                            .put("center_y", item.region.centerY)
                            .put("width", item.region.width)
                            .put("height", item.region.height)
                            .put("confidence", item.confidence))
                    }
                    onProgress(1f)
                    return@withContext JSONObject()
                        .put("worker", "TRACK")
                        .put("mode", "OBJECT_TEMPLATE_MATCHING")
                        .put("algorithm", "adaptive_block_matching")
                        .put("keyframe_count", keyframes.length())
                        .put("keyframes", keyframes)
                }
                val config = StabilizationEngine.StabilizationConfig(
                    smoothingStrength = inputs.optDouble("smoothing_strength", 0.5).toFloat(),
                    cropPercentage = inputs.optDouble("crop_percentage", 0.15).toFloat(),
                    smoothingWindow = inputs.optInt("smoothing_window", 5).coerceIn(1, 61),
                )
                val motion = tracking.analyzeMotion(source, config) { progress ->
                    onProgress(progress.coerceIn(0f, 1f))
                } ?: throw IllegalStateException("TRACK motion analysis is unsupported for this media/device")
                currentCoroutineContext().ensureActive()
                val raw = JSONArray()
                motion.transforms.forEach { frame ->
                    raw.put(JSONObject()
                        .put("frame_index", frame.frameIndex)
                        .put("timestamp_ms", frame.timestampMs)
                        .put("dx", frame.dx).put("dy", frame.dy)
                        .put("angle", frame.dAngle).put("scale", frame.dScale)
                        .put("confidence", frame.confidence))
                }
                val smoothed = JSONArray()
                motion.smoothedTransforms.forEach { frame ->
                    smoothed.put(JSONObject()
                        .put("frame_index", frame.frameIndex)
                        .put("timestamp_ms", frame.timestampMs)
                        .put("dx", frame.dx).put("dy", frame.dy)
                        .put("angle", frame.dAngle).put("scale", frame.dScale)
                        .put("confidence", frame.confidence))
                }
                JSONObject()
                    .put("worker", "TRACK")
                    .put("frame_count", motion.frameCount)
                    .put("fps", motion.fps)
                    .put("source_duration_ms", motion.sourceDurationMs)
                    .put("average_shake_magnitude", motion.averageShakeMagnitude)
                    .put("max_shake_magnitude", motion.maxShakeMagnitude)
                    .put("recommended_crop_scale", motion.recommendedCropScale)
                    .put("analysis_time_ms", motion.analysisTimeMs)
                    .put("transforms", raw)
                    .put("smoothed_transforms", smoothed)
            }
            "FLOW" -> {
                check(interpolation.verifyModel()) { "FLOW RIFE model is missing or failed checksum verification" }
                val multiplier = inputs.optInt("multiplier", 2)
                require(multiplier in setOf(2, 4, 8)) { "FLOW multiplier must be 2, 4, or 8" }
                val resolutionCap = inputs.optInt("resolution_cap", 720).coerceIn(256, 2160)
                val output = createOutput("flow", ".mp4")
                val staging = createOutput(".flow-stage", ".mp4")
                try {
                    val result = interpolation.interpolateFrames(
                        inputUri = source,
                        outputUri = Uri.fromFile(staging),
                        config = FrameInterpolationEngine.SlowMotionConfig(
                            multiplier = multiplier,
                            quality = FrameInterpolationEngine.SlowMotionConfig.Quality.EXPORT,
                            resolutionCap = resolutionCap,
                        ),
                        onProgress = { onProgress(it.coerceIn(0f, 1f)) },
                    ) ?: throw IllegalStateException("FLOW interpolation failed or exceeded engine limits")
                    currentCoroutineContext().ensureActive()
                    check(staging.isFile && staging.length() > 0L) {
                        "Phase 2 worker produced an empty output artifact"
                    }
                    syncOutputFile(staging)
                    currentCoroutineContext().ensureActive()
                    check(staging.renameTo(output)) {
                        "FLOW could not atomically publish its interpolated video"
                    }
                    JSONObject()
                        .put("worker", "FLOW")
                        .put("output_path", output.canonicalPath)
                        .put("output_bytes", output.length())
                        .put("original_frame_count", result.originalFrameCount)
                        .put("interpolated_frame_count", result.interpolatedFrameCount)
                        .put("processing_time_ms", result.processingTimeMs)
                        .put("used_ml_model", result.usedMlModel)
                } catch (failure: Throwable) {
                    staging.delete()
                    output.delete()
                    throw failure
                }
            }
            "UPSCALE" -> {
                check(upscale.verifyModel()) { "UPSCALE Real-ESRGAN model is missing or failed checksum verification" }
                val scaleFactor = inputs.optInt("scale_factor", 4)
                require(scaleFactor == 4) { "UPSCALE currently supports the verified x4plus model only" }
                val quality = when (inputs.optString("quality", "BALANCED").uppercase()) {
                    "FAST" -> UpscaleEngine.UpscaleConfig.Quality.FAST
                    "HIGH" -> UpscaleEngine.UpscaleConfig.Quality.HIGH
                    "BALANCED" -> UpscaleEngine.UpscaleConfig.Quality.BALANCED
                    else -> throw IllegalArgumentException("UPSCALE quality must be FAST, BALANCED, or HIGH")
                }
                val output = createOutput("upscale", ".mp4")
                val staging = createOutput(".upscale-stage", ".mp4")
                try {
                    val result = upscale.upscaleVideo(
                        uri = source,
                        config = UpscaleEngine.UpscaleConfig(
                            scaleFactor = 4,
                            modelVariant = UpscaleEngine.UpscaleConfig.ModelVariant.X4PLUS,
                            quality = quality,
                        ),
                        outputUri = Uri.fromFile(staging),
                        onProgress = { onProgress(it.coerceIn(0f, 1f)) },
                    ) ?: throw IllegalStateException("UPSCALE inference failed or exceeded engine limits")
                    currentCoroutineContext().ensureActive()
                    check(staging.isFile && staging.length() > 0L) {
                        "Phase 2 worker produced an empty output artifact"
                    }
                    syncOutputFile(staging)
                    currentCoroutineContext().ensureActive()
                    check(staging.renameTo(output)) {
                        "UPSCALE could not atomically publish its upscaled video"
                    }
                    JSONObject()
                        .put("worker", "UPSCALE")
                        .put("output_path", output.canonicalPath)
                        .put("output_bytes", output.length())
                        .put("frames_processed", result.framesProcessed)
                        .put("output_width", result.outputWidth)
                        .put("output_height", result.outputHeight)
                        .put("processing_time_ms", result.totalProcessingTimeMs)
                        .put("average_frame_time_ms", result.averageFrameTimeMs)
                } catch (failure: Throwable) {
                    staging.delete()
                    output.delete()
                    throw failure
                }
            }
            else -> throw IllegalArgumentException("Unsupported Phase 2 worker: $codename")
        }
    }

    suspend fun importGraniteEditModel(uri: Uri): File = graniteEditModel.installFromUri(uri)

    suspend fun isGraniteEditModelInstalled(): Boolean = graniteEditModel.isInstalled()

    suspend fun releaseGraniteEditModel() = graniteEditModel.release()

    /** Flush completed media bytes before atomically publishing the cache artifact. */
    private fun syncOutputFile(file: File) {
        java.io.RandomAccessFile(file, "rw").use { it.fd.sync() }
    }

    private fun createOutput(prefix: String, extension: String): File {
        val root = File(appContext.cacheDir, "moli-phase-two")
        check(root.isDirectory || root.mkdirs()) { "Unable to create private Phase 2 output directory" }
        return File(root, "$prefix-${UUID.randomUUID()}$extension")
    }

    private fun capability(code: String, ready: Boolean, backend: String) = JSONObject()
        .put("codename", code)
        .put("kind", "android_host_adapter")
        .put("registered", true)
        .put("available", ready)
        .put("availability", if (ready) "ready" else "verified_model_required")
        .put("backend", backend)
}
