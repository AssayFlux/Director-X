package com.directorx.editor.nativeengine

import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class MoliJobEvent(
    val jobId: String,
    val stepId: String,
    val status: String,
    val attempt: Int,
    val message: String,
)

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
    private external fun nativeDrainJobEvents(jobId: String): String
    private external fun nativeCancelJob(jobId: String): Boolean

    fun isLoaded(): Boolean = loaded

    private const val EVENT_POLL_INTERVAL_MS = 40L
    private const val EVENT_POLLER_JOIN_TIMEOUT_MS = 250L

    fun engineInfo(): String? =
        if (loaded) runCatching { nativeEngineInfo() }.getOrNull() else null

    fun workerCatalog(): String? =
        if (loaded) runCatching { nativeWorkerCatalog() }.getOrNull() else null

    /**
     * Submit a MOLI plan from an IO coroutine. The JSON contract is:
     * {"goal":"...", "inputs":{}, "steps":[{"id":"probe","tool":"LENS","inputs":{...}}]}.
     * Long-running native work never runs on the Android main thread.
     */
    suspend fun runJob(
        jobId: String,
        requestJson: String,
        onEvent: ((MoliJobEvent) -> Unit)? = null,
    ): String = jobMutex.withLock {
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

            val polling = AtomicBoolean(onEvent != null)
            fun deliverPendingEvents() {
                if (onEvent == null || !continuation.isActive) return
                runCatching {
                    val pending = JSONArray(nativeDrainJobEvents(jobId))
                    for (index in 0 until pending.length()) {
                        val event = pending.getJSONObject(index)
                        runCatching {
                            onEvent(
                                MoliJobEvent(
                                    jobId = event.optString("jobId", jobId),
                                    stepId = event.optString("stepId"),
                                    status = event.optString("status"),
                                    attempt = event.optInt("attempt"),
                                    message = event.optString("message"),
                                )
                            )
                        }
                    }
                }
            }

            val poller = if (onEvent != null) Thread({
                while (polling.get()) {
                    deliverPendingEvents()
                    try {
                        Thread.sleep(EVENT_POLL_INTERVAL_MS)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }, "DirectorX-MOLI-events-$jobId").apply {
                isDaemon = true
                start()
            } else null

            continuation.invokeOnCancellation {
                polling.set(false)
                poller?.interrupt()
                runCatching { nativeCancelJob(jobId) }
            }

            val worker = Thread({
                try {
                    val result = nativeRunJob(jobId, requestJson)
                    polling.set(false)
                    poller?.interrupt()
                    poller?.join(EVENT_POLLER_JOIN_TIMEOUT_MS)
                    deliverPendingEvents()
                    if (continuation.isActive) continuation.resume(result)
                } catch (failure: Throwable) {
                    polling.set(false)
                    poller?.interrupt()
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }, "DirectorX-MOLI-$jobId").apply { isDaemon = true }

            try {
                worker.start()
            } catch (failure: Throwable) {
                polling.set(false)
                poller?.interrupt()
                continuation.resumeWithException(failure)
            }
        }
    }

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }
}
