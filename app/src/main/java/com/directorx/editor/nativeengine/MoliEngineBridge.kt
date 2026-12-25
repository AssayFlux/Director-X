package com.directorx.editor.nativeengine

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    // The shared native Engine and its memory governor are process-wide. Keep
    // Android job execution bounded until the native scheduler owns concurrency.
    private val jobMutex = Mutex()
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
    suspend fun runJob(jobId: String, requestJson: String): String = jobMutex.withLock {
        check(loaded) { "MOLI native engine is not loaded" }
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        require(requestJson.isNotBlank()) { "requestJson must not be blank" }
        suspendCancellableCoroutine { continuation ->
            if (!continuation.isActive) return@suspendCancellableCoroutine
            if (!nativeBeginJob(jobId)) {
                continuation.resumeWithException(
                    IllegalStateException("A MOLI job with this jobId is already active")
                )
                return@suspendCancellableCoroutine
            }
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

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }
}
