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

    suspend fun probe(uri: Uri): JSONObject = withContext(Dispatchers.IO) {
        check(MoliEngineBridge.isLoaded()) {
            "MOLI native engine is unavailable on this device"
        }

        val lens = JSONArray(MoliEngineBridge.workerCatalog() ?: "[]")
            .let { workers ->
                (0 until workers.length())
                    .map { workers.getJSONObject(it) }
                    .firstOrNull { it.optString("codename") == "LENS" }
            }
        check(lens?.optBoolean("available", false) == true) {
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
            source.use { input ->
                staged.outputStream().buffered().use { output ->
                    input.copyTo(output, DEFAULT_BUFFER_SIZE)
                }
            }
            require(staged.isFile && staged.length() > 0L) {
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
