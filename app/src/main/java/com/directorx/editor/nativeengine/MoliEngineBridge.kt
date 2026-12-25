package com.directorx.editor.nativeengine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    suspend fun runJob(jobId: String, requestJson: String): String =
        withContext(Dispatchers.IO) {
            check(loaded) { "MOLI native engine is not loaded" }
            require(jobId.isNotBlank()) { "jobId must not be blank" }
            require(requestJson.isNotBlank()) { "requestJson must not be blank" }
            nativeRunJob(jobId, requestJson)
        }

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }
}
