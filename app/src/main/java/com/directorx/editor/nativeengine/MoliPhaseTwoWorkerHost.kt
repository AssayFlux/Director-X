package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import com.directorx.editor.engine.FrameInterpolationEngine
import com.directorx.editor.engine.FrameInterpolationModelState
import com.directorx.editor.engine.StabilizationEngine
import com.directorx.editor.engine.UpscaleEngine
import com.directorx.editor.engine.UpscaleModelState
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
 * Android-hosted Phase 2 workers. These use the app's existing on-device engines;
 * they are not native C++ Tool registrations and are reported separately as such.
 */
@Singleton
internal class MoliPhaseTwoWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val tracking: StabilizationEngine,
    private val interpolation: FrameInterpolationEngine,
    private val upscale: UpscaleEngine,
) {
    private val appContext = context.applicationContext

    suspend fun availability(): JSONArray = withContext(Dispatchers.IO) {
        JSONArray()
            .put(capability("TRACK", true, "Android bounded sparse-motion analysis; no downloaded model"))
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
        val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("$codename requires a non-empty SAF uri")
        val source = Uri.parse(uriText)
        require(source.scheme == "content" || source.scheme == "file") {
            "$codename accepts only content:// or file:// media URIs"
        }
        when (codename.uppercase()) {
            "TRACK" -> {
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
                    check(staging.isFile && staging.length() > 0L && staging.renameTo(output)) {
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
                    check(staging.isFile && staging.length() > 0L && staging.renameTo(output)) {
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
