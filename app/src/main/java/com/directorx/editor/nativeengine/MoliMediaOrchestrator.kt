package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Android entry point for MOLI-managed media probing.
 *
 * SAF access remains in Android. The selected document is staged into a
 * private cache directory, then the LENS worker probes it through the
 * in-process FFmpeg C API. No command-line process or FFmpegKit is involved.
 */
internal class MoliMediaOrchestrator(context: Context) {
    private val appContext = context.applicationContext

    /** Execute SCRIBE through MOLI and return the private SRT artifact. */
    suspend fun writeSubtitles(segments: JSONArray): File = withContext(Dispatchers.IO) {
        require(segments.length() in 1..10_000) { "SCRIBE requires 1..10000 caption segments" }
        check(MoliEngineBridge.isLoaded()) { "MOLI native engine is not loaded" }
        val outputRoot = File(appContext.cacheDir, "moli-outputs")
        check(outputRoot.isDirectory || outputRoot.mkdirs()) {
            "Unable to create private MOLI output directory"
        }
        val output = File(outputRoot, "captions-${UUID.randomUUID()}.srt")
        val request = JSONObject(buildScribeRequest(
            segments = segments,
            outputPath = output.canonicalPath,
            allowedRoot = outputRoot.canonicalPath
        ))
        try {
            val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request.toString()))
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI SCRIBE failed" }
            }
            val stepResult = result.optJSONArray("steps")?.optJSONObject(0)
            check(stepResult?.optString("status") == "succeeded") {
                stepResult?.optString("error").orEmpty().ifBlank { "MOLI SCRIBE did not complete" }
            }
            check(output.isFile && output.length() > 0L) {
                "MOLI SCRIBE reported success without publishing an SRT file"
            }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        }
    }

    suspend fun probe(uri: Uri): JSONObject = withContext(Dispatchers.IO) {
        check(isAvailable()) {
            "MOLI LENS is not registered; the direct FFmpeg runtime is not linked for this ABI"
        }

        val stagingRoot = File(appContext.cacheDir, "moli-inputs")
        check(stagingRoot.isDirectory || stagingRoot.mkdirs()) {
            "Unable to create private MOLI staging directory"
        }
        val staged = File.createTempFile("lens-", ".media", stagingRoot)
        try {
            val source = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Unable to open selected media document")
            var copied = 0L
            source.use { input ->
                staged.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        copied += count
                        require(copied <= MAX_STAGED_MEDIA_BYTES) {
                            "Selected media exceeds the MOLI staging limit"
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            require(copied > 0L && staged.isFile) {
                "Selected media document is empty"
            }

            val request = buildProbeRequest(staged.absolutePath, stagingRoot.canonicalPath)
            val rawResult = MoliEngineBridge.runJob(UUID.randomUUID().toString(), request)
            val result = JSONObject(rawResult)
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI LENS probe failed" }
            }
            val steps = result.optJSONArray("steps")
            val step = steps?.optJSONObject(0)
            check(step?.optString("status") == "succeeded") {
                step?.optString("error").orEmpty().ifBlank { "MOLI LENS did not complete" }
            }
            step?.optJSONObject("outputs")
                ?: throw IllegalStateException("MOLI LENS returned no probe metadata")
        } finally {
            staged.delete()
        }
    }

    companion object {
        internal fun isAvailable(): Boolean {
            if (!MoliEngineBridge.isLoaded()) return false
            return runCatching {
                val workers = JSONArray(MoliEngineBridge.workerCatalog() ?: "[]")
                (0 until workers.length()).any { index ->
                    val worker = workers.getJSONObject(index)
                    worker.optString("codename") == "LENS" && worker.optBoolean("available", false)
                }
            }.getOrDefault(false)
        }

        private const val MAX_STAGED_MEDIA_BYTES = 2L * 1024L * 1024L * 1024L

        internal fun buildScribeRequest(segments: JSONArray, outputPath: String, allowedRoot: String): String {
            require(segments.length() in 1..10_000) { "SCRIBE requires 1..10000 caption segments" }
            require(outputPath.isNotBlank() && allowedRoot.isNotBlank())
            val step = JSONObject()
                .put("id", "write-subtitles")
                .put("tool", "SCRIBE")
                .put("inputs", JSONObject()
                    .put("allowed_root", allowedRoot)
                    .put("output_path", outputPath)
                    .put("segments", segments))
            return JSONObject()
                .put("goal", "Write timestamped captions as an SRT artifact")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }

        internal fun buildProbeRequest(inputPath: String, allowedRoot: String): String {
            require(inputPath.isNotBlank() && allowedRoot.isNotBlank())
            val step = JSONObject()
                .put("id", "probe-media")
                .put("tool", "LENS")
                .put(
                    "inputs",
                    JSONObject()
                        .put("input_path", inputPath)
                        .put("allowed_root", allowedRoot)
                )
            return JSONObject()
                .put("goal", "Probe selected media using the Android MOLI LENS worker")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }
    }
}
