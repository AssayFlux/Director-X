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
internal data class MoliJobEvent(
    val jobId: String,
    val stepId: String,
    val status: String,
    val attempt: Int,
    val message: String,
)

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
    private external fun nativePollJobEvents(jobId: String): String
    private external fun nativeFinishJob(jobId: String)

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
        onEvent: (MoliJobEvent) -> Unit = {},
    ): String = jobMutex.withLock {
        check(loaded) { "MOLI native engine is not loaded" }
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        require(requestJson.isNotBlank()) { "requestJson must not be blank" }
        check(nativeBeginJob(jobId)) { "A MOLI job with this jobId is already active" }

        val completion = CompletableDeferred<String>()
        val seenEvents = mutableSetOf<MoliJobEvent>()
        val worker = Thread({
            try {
                completion.complete(nativeRunJob(jobId, requestJson))
            } catch (failure: Throwable) {
                completion.completeExceptionally(failure)
            }
        }, "DirectorX-MOLI-$jobId").apply { isDaemon = true }

        fun dispatch(events: JSONArray?) {
            if (events == null) return
            for (index in 0 until events.length()) {
                val raw = events.optJSONObject(index) ?: continue
                val event = MoliJobEvent(
                    jobId = raw.optString("jobId", jobId),
                    stepId = raw.optString("stepId"),
                    status = raw.optString("status", "unknown"),
                    attempt = raw.optInt("attempt", 0).coerceAtLeast(0),
                    message = raw.optString("message"),
                )
                if (seenEvents.add(event)) runCatching { onEvent(event) }
            }
        }

        fun pollEvents() {
            val pending = runCatching { nativePollJobEvents(jobId) }.getOrNull() ?: return
            dispatch(runCatching { JSONArray(pending) }.getOrNull())
        }

        try {
            worker.start()
            while (!completion.isCompleted) {
                pollEvents()
                delay(100)
            }
            pollEvents()
            val result = completion.await()
            dispatch(runCatching { JSONObject(result).optJSONArray("events") }.getOrNull())
            result
        } catch (cancelled: CancellationException) {
            runCatching { nativeCancelJob(jobId) }
            withContext(NonCancellable) {
                while (!completion.isCompleted) {
                    pollEvents()
                    delay(50)
                }
                pollEvents()
                runCatching {
                    completion.await()
                }.onSuccess { result ->
                    dispatch(runCatching { JSONObject(result).optJSONArray("events") }.getOrNull())
                }
            }
            throw cancelled
        } finally {
            runCatching { nativeFinishJob(jobId) }
        }
    }

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }
}
