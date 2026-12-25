package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Minimal JNI visibility for the integrated MOLI core.
 *
 * This bridge exposes cancellable MOLI job execution. The initial Android
 * FFmpeg-backed LENS adapter is registered only when the pinned native runtime
 * is linked; catalogue entries without a concrete adapter remain unavailable.
 */
internal object MoliEngineBridge {
    private val loaded: Boolean = runCatching {
        System.loadLibrary("directorx_moli")
        true
    }.getOrDefault(false)

    private external fun nativeEngineInfo(): String
    private external fun nativeWorkerCatalog(): String
    private external fun nativeBeginJob(jobId: String): Boolean
    private external fun nativeRunJob(jobId: String, requestJson: String): String
    private external fun nativeCancelJob(jobId: String): Boolean

    fun isLoaded(): Boolean = loaded

    fun engineInfo(): String? =
        if (loaded) runCatching { nativeEngineInfo() }.getOrNull() else null

    fun workerCatalog(): String? =
        if (loaded) runCatching { nativeWorkerCatalog() }.getOrNull() else null

    /**
     * Submit a MOLI plan from an IO coroutine. The JSON contract is:
     * {"goal":"...", "inputs":{}, "steps":[{"id":"probe","tool":"LENS","inputs":{...}}]}.
     * Long-running native work never runs on the Android main thread.
     */
    suspend fun runJob(jobId: String, requestJson: String): String {
        check(loaded) { "MOLI native engine is not loaded" }
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        require(requestJson.isNotBlank()) { "requestJson must not be blank" }
        check(nativeBeginJob(jobId)) { "A MOLI job with this jobId is already active" }
        return suspendCancellableCoroutine { continuation ->
            val worker = Thread({
                try {
                    val result = nativeRunJob(jobId, requestJson)
                    if (continuation.isActive) continuation.resume(result)
                } catch (failure: Throwable) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }, "DirectorX-MOLI-$jobId").apply { isDaemon = true }
            continuation.invokeOnCancellation {
                runCatching { nativeCancelJob(jobId) }
            }
            // Always enter nativeRunJob after registration. If cancellation won
            // the race, its stop token is already requested and nativeRunJob
            // performs the normal registry cleanup before returning.
            worker.start()
        }
    }

    /**
     * Stage a SAF-selected media document into app-private cache and run the
     * concrete MOLI LENS worker. The staged file is always removed afterwards.
     */
    suspend fun probeMediaUri(context: Context, uri: Uri, jobId: String): String =
        withContext(Dispatchers.IO) {
            check(loaded) { "MOLI native engine is not loaded" }
            require(jobId.isNotBlank()) { "jobId must not be blank" }
            val staged = java.io.File.createTempFile("directorx-moli-lens-", ".media", context.cacheDir)
            try {
                val source = context.contentResolver.openInputStream(uri)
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
                require(copied > 0L && staged.isFile) { "Selected media document is empty" }
                val step = JSONObject()
                    .put("id", "probe")
                    .put("tool", "LENS")
                    .put("inputs", JSONObject()
                        .put("input_path", staged.canonicalPath)
                        .put("allowed_root", context.cacheDir.canonicalPath))
                val request = JSONObject()
                    .put("goal", "Inspect selected media metadata")
                    .put("inputs", JSONObject())
                    .put("steps", JSONArray().put(step))
                runJob(jobId, request.toString())
            } finally {
                staged.delete()
            }
        }

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }

    private const val MAX_STAGED_MEDIA_BYTES = 2L * 1024L * 1024L * 1024L
}
