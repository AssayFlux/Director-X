package com.directorx.editor.engine.segmentation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TemporalMatteSmootherTest {
    @Test
    fun blendsAdjacentForwardFramesWithoutChangingDimensions() {
        val smoother = TemporalMatteSmoother(previousFrameWeight = 0.25f)
        val first = SegmentationResult(byteArrayOf(0, 100, -1), 3, 1, 0.5f)
        val second = SegmentationResult(byteArrayOf(100, 100, 0), 3, 1, 0.5f)

        smoother.smooth(first, 0L)
        val output = smoother.smooth(second, 33_333L)

        assertArrayEquals(byteArrayOf(75, 100, 63), output.mask)
        assertEquals(3, output.width)
        assertEquals(1, output.height)
    }

    @Test
    fun resetsAfterSeekOrLargeTimestampGap() {
        val smoother = TemporalMatteSmoother()
        smoother.smooth(SegmentationResult(byteArrayOf(0), 1, 1, 0f), 100_000L)
        val seek = smoother.smooth(SegmentationResult(byteArrayOf(200.toByte()), 1, 1, 1f), 50_000L)
        assertArrayEquals(byteArrayOf(200.toByte()), seek.mask)

        val gap = smoother.smooth(SegmentationResult(byteArrayOf(20), 1, 1, 0f), 500_000L)
        assertArrayEquals(byteArrayOf(20.toByte()), gap.mask)
    }

    @Test
    fun dimensionChangesResetHistory() {
        val smoother = TemporalMatteSmoother()
        smoother.smooth(SegmentationResult(byteArrayOf(0), 1, 1, 0f), 0L)
        val output = smoother.smooth(SegmentationResult(byteArrayOf(220.toByte(), 220.toByte()), 2, 1, 1f), 33_000L)
        assertArrayEquals(byteArrayOf(220.toByte(), 220.toByte()), output.mask)
    }
}
