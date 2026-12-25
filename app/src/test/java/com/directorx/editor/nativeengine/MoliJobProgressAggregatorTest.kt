package com.directorx.editor.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Test

class MoliJobProgressAggregatorTest {
    @Test
    fun aggregatesStepProgressAndRemainsMonotonic() {
        val aggregator = MoliJobProgressAggregator(stepCount = 2)
        val firstStep = MoliJobEvent(
            jobId = "job",
            stepId = "probe",
            status = "running",
            attempt = 1,
            message = "probing",
            progress = 0.5f,
        )
        val secondStep = MoliJobEvent(
            jobId = "job",
            stepId = "validate",
            status = "running",
            attempt = 1,
            message = "validating",
            progress = 0.5f,
        )

        assertEquals(0.25f, aggregator.update(firstStep).jobProgress, 0.0001f)
        assertEquals(0.5f, aggregator.update(secondStep).jobProgress, 0.0001f)
        assertEquals(0.65f, aggregator.update(firstStep.copy(progress = 0.8f)).jobProgress, 0.0001f)
        assertEquals(0.65f, aggregator.update(firstStep.copy(progress = 0.2f)).jobProgress, 0.0001f)
        aggregator.update(firstStep.copy(status = "succeeded", progress = 0f))
        assertEquals(
            1f,
            aggregator.update(secondStep.copy(status = "succeeded", progress = 0f)).jobProgress,
            0.0001f,
        )
    }

    @Test
    fun skippedStepsCountAsCompleted() {
        val aggregator = MoliJobProgressAggregator(stepCount = 2)
        val skipped = MoliJobEvent(
            jobId = "job",
            stepId = "optional",
            status = "skipped",
            attempt = 0,
            message = "not required",
        )

        assertEquals(0.5f, aggregator.update(skipped).jobProgress, 0.0001f)
    }
}
