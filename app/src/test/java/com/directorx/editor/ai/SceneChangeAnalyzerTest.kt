package com.directorx.editor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneChangeAnalyzerTest {
    @Test fun identicalFramesHaveNoSceneChange() {
        assertEquals(0f, SceneChangeAnalyzer.meanAbsoluteDifference(intArrayOf(0, 80, 255), intArrayOf(0, 80, 255)), 0f)
    }

    @Test fun oppositeLumaFramesProduceMaximumDifference() {
        assertEquals(1f, SceneChangeAnalyzer.meanAbsoluteDifference(intArrayOf(0, 0, 0), intArrayOf(255, 255, 255)), 0f)
    }

    @Test fun abruptCutExceedsConfiguredHintThreshold() {
        val score = SceneChangeAnalyzer.meanAbsoluteDifference(IntArray(64) { 20 }, IntArray(64) { 220 })
        assertTrue(score >= 0.28f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun mismatchedFrameDimensionsAreRejected() {
        SceneChangeAnalyzer.meanAbsoluteDifference(intArrayOf(0), intArrayOf(0, 1))
    }
}
