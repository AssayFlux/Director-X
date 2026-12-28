package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SileroVadPostProcessorTest {
    @Test
    fun returnsEmptyForSilence() {
        assertTrue(SileroVadPostProcessor.toSegments(List(40) { 0.02f }).isEmpty())
    }

    @Test
    fun detectsSpeechWithLeadingAndTrailingPadding() {
        val probabilities = buildList {
            repeat(10) { add(0.01f) }
            repeat(15) { add(0.92f) }
            repeat(10) { add(0.04f) }
        }

        val segment = SileroVadPostProcessor.toSegments(probabilities).single()
        assertEquals(290L, segment.startMs)
        assertEquals(1_070L, segment.endMs)
    }

    @Test
    fun bridgesBriefLowProbabilityGapsWithHysteresis() {
        val probabilities = buildList {
            repeat(8) { add(0.9f) }
            repeat(3) { add(0.2f) }
            repeat(8) { add(0.8f) }
        }

        assertEquals(1, SileroVadPostProcessor.toSegments(probabilities).size)
    }

    @Test
    fun splitsSpeechAfterMinimumSilenceAndDropsShortNoiseBursts() {
        val probabilities = buildList {
            repeat(2) { add(0.95f) }
            repeat(10) { add(0.01f) }
            repeat(15) { add(0.95f) }
            repeat(10) { add(0.01f) }
        }

        val segments = SileroVadPostProcessor.toSegments(probabilities)
        assertEquals(1, segments.size)
        assertTrue(segments.single().endMs > segments.single().startMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteModelProbabilities() {
        SileroVadPostProcessor.toSegments(listOf(0.2f, Float.NaN))
    }
}
