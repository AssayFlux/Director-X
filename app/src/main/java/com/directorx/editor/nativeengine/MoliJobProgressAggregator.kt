package com.directorx.editor.nativeengine

/**
 * Monotonic, equal-weight aggregation for the ordered steps in one MOLI plan.
 * A succeeded or skipped step is complete; a failed step retains its last
 * reported fraction so the final diagnostic event does not make progress jump.
 */
internal class MoliJobProgressAggregator(stepCount: Int) {
    private val totalSteps = stepCount.coerceAtLeast(1)
    private val progressByStep = mutableMapOf<String, Float>()

    fun update(event: MoliJobEvent): MoliJobEvent {
        val completedProgress = if (event.status == "succeeded" || event.status == "skipped") {
            1f
        } else {
            if (event.progress.isFinite()) event.progress.coerceIn(0f, 1f) else 0f
        }
        val previousProgress = progressByStep[event.stepId] ?: 0f
        progressByStep[event.stepId] = maxOf(previousProgress, completedProgress)
        val jobProgress = (progressByStep.values.sum() / totalSteps).coerceIn(0f, 1f)
        return event.copy(jobProgress = jobProgress)
    }
}
