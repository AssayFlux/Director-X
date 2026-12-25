package com.directorx.editor.nativeengine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Minimal JNI visibility for the integrated MOLI core.
 *
 * This bridge exposes cancellable MOLI job execution and bounded worker progress
 * events. Android FFmpeg-backed LENS, ORBIT and FORGE adapters are registered only
 * when the pinned native runtime is linked; unavailable catalogue entries are not
 * represented as executable workers.
 */
internal data class MoliJobEvent(
    val jobId: String,
    val stepId: String,
    val status: String,
    val attempt: Int,
    val message: String,
    val progress: Float = 0f,
    val jobProgress: Float = 0f,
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
    private external fun nativeCancelJob(jobId: String): Boolean
    private external fun nativePollJobEvents(jobId: String): String
    private external fun nativeFinishJob(jobId: String)

    fun isLoaded(): Boolean = loaded

    private const val EVENT_POLL_INTERVAL_MS = 40L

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
        val stepProgress = mutableMapOf<String, Float>()
        val plannedStepCount = try {
            JSONObject(requestJson).optJSONArray("steps")?.length()?.coerceAtLeast(1) ?: 1
        } catch (_: Exception) {
            1
        }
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
                    progress = raw.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
                )
                if (seenEvents.add(event)) {
                    val completedProgress = if (event.status == "succeeded" || event.status == "skipped") {
                        1f
                    } else {
                        event.progress
                    }
                    val previousProgress = stepProgress[event.stepId] ?: 0f
                    stepProgress[event.stepId] = maxOf(previousProgress, completedProgress)
                    val jobProgress = (stepProgress.values.sum() / plannedStepCount).coerceIn(0f, 1f)
                    runCatching { onEvent(event.copy(jobProgress = jobProgress)) }
                }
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
                delay(EVENT_POLL_INTERVAL_MS)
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
                    delay(EVENT_POLL_INTERVAL_MS)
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
