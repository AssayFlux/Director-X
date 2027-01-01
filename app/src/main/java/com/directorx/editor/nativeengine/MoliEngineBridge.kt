package com.directorx.editor.nativeengine

import java.util.concurrent.atomic.AtomicInteger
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
 * JNI boundary for the integrated MOLI core and Android host-worker adapters.
 *
 * Native C++ owns plan validation, ToolRegistry dispatch, admission and job
 * cancellation. SAGE is a deterministic native JobPlanner; GRANITE is a native
 * advisory telemetry Tool. PIXEL/VOX/VISION/SIGLIP2/VAD/YAMNET/OBJECTS/POSE/TRACK/FLOW/UPSCALE/
 * CHROMA/DENOISE/BEAT/SCENE/GRANITE_EDIT are Android-hosted JNI Tools; LENS/ORBIT/
 * FORGE/SCRIBE/WAVE/GRANITE are native registered Tools.
 */
data class MoliJobEvent(
    val jobId: String,
    val stepId: String,
    val status: String,
    val attempt: Int,
    val message: String,
    val progress: Float = 0f,
    val jobProgress: Float = 0f,
)

internal object MoliEngineBridge {
    // Native execution is serialized until the C++ scheduler owns concurrency.
    // Bound the number of active + waiting Kotlin submissions so callers cannot
    // create an unbounded coroutine backlog around the native engine.
    private val jobMutex = Mutex()
    private val pendingJobs = AtomicInteger(0)
    private val loaded: Boolean = try {
        System.loadLibrary("directorx_moli")
        true
    } catch (_: LinkageError) {
        false
    } catch (_: Exception) {
        false
    }

    private external fun nativeEngineInfo(): String
    private external fun nativeAttachHostDispatcher(dispatcher: Any)
    private external fun nativeIsJobCancelled(jobId: String): Boolean
    private external fun nativeReportWorkerProgress(jobId: String, stepId: String, progress: Float, message: String)
    private external fun nativeWorkerCatalog(): String
    private external fun nativeBeginJob(jobId: String): Boolean
    private external fun nativeRunJob(jobId: String, requestJson: String): String
    private external fun nativeCancelJob(jobId: String): Boolean
    private external fun nativePollJobEvents(jobId: String): String
    private external fun nativeFinishJob(jobId: String)
    private external fun nativeAcquireExternalMemory(reservationId: String, requestedBytes: Long): String
    private external fun nativeReleaseExternalMemory(reservationId: String): Boolean

    fun isLoaded(): Boolean = loaded

    /** Reserve a direct native media workload from the same MADAM controller as MOLI Tools. */
    fun acquireExternalMemory(reservationId: String, requestedBytes: Long): String {
        check(loaded) { "MADAM native memory admission is not loaded" }
        require(reservationId.isNotBlank() && requestedBytes > 0L)
        return nativeAcquireExternalMemory(reservationId, requestedBytes)
    }

    /** Release an external native media reservation after its worker has drained. */
    fun releaseExternalMemory(reservationId: String): Boolean =
        loaded && reservationId.isNotBlank() &&
            runCatching { nativeReleaseExternalMemory(reservationId) }.getOrDefault(false)

    /** Attach the Android orchestrator so native Tool calls can enter Kotlin engines. */
    fun attachHostDispatcher(dispatcher: Any) {
        check(loaded) { "MOLI native engine is not loaded" }
        nativeAttachHostDispatcher(dispatcher)
    }

    fun isNativeJobCancelled(jobId: String): Boolean =
        !loaded || runCatching { nativeIsJobCancelled(jobId) }.getOrDefault(true)

    fun reportNativeWorkerProgress(jobId: String, stepId: String, progress: Float, message: String) {
        if (loaded) runCatching {
            nativeReportWorkerProgress(jobId, stepId, progress.coerceIn(0f, 1f), message)
        }
    }

    private const val EVENT_POLL_INTERVAL_MS = 40L
    private const val MAX_PENDING_JOBS = 4

    fun engineInfo(): String? =
        if (loaded) runCatching { nativeEngineInfo() }.getOrNull() else null

    fun workerCatalog(): String? =
        if (loaded) runCatching { nativeWorkerCatalog() }.getOrNull() else null

    /**
     * Submit a MOLI plan from an IO coroutine. The JSON contract accepts either
     * {"goal":"...", "inputs":{}, "steps":[{"id":"probe","tool":"LENS","inputs":{...}}]}
     * or {"planner":"SAGE","goal":"...","inputs":{...}}.
     * Long-running native work never runs on the Android main thread.
     */
    suspend fun runJob(
        jobId: String,
        requestJson: String,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): String {
        check(loaded) { "MOLI native engine is not loaded" }
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        require(requestJson.isNotBlank()) { "requestJson must not be blank" }

        val pending = pendingJobs.incrementAndGet()
        if (pending > MAX_PENDING_JOBS) {
            pendingJobs.decrementAndGet()
            throw IllegalStateException("MOLI queue is full; at most $MAX_PENDING_JOBS jobs may be active or waiting")
        }

        return try {
            jobMutex.withLock {
                check(nativeBeginJob(jobId)) { "A MOLI job with this jobId is already active" }

                val completion = CompletableDeferred<String>()
                val seenEvents = mutableSetOf<MoliJobEvent>()
                val plannedStepCount = try {
                    JSONObject(requestJson).optJSONArray("steps")?.length()?.coerceAtLeast(1) ?: 1
                } catch (_: Exception) {
                    1
                }
                val progressAggregator = MoliJobProgressAggregator(plannedStepCount)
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
                            runCatching { onEvent(progressAggregator.update(event)) }
                        }
                    }
                }

                fun pollEvents() {
                    val pendingEvents = runCatching { nativePollJobEvents(jobId) }.getOrNull() ?: return
                    dispatch(runCatching { JSONArray(pendingEvents) }.getOrNull())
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
        } finally {
            pendingJobs.decrementAndGet()
        }
    }

    /** Request cooperative cancellation of a currently running native job. */
    fun cancelJob(jobId: String): Boolean {
        require(jobId.isNotBlank()) { "jobId must not be blank" }
        return loaded && runCatching { nativeCancelJob(jobId) }.getOrDefault(false)
    }
}
