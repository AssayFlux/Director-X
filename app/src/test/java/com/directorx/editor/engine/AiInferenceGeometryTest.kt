package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class AiInferenceGeometryTest {
    @Test
    fun `SAM letterbox preserves portrait aspect ratio`() {
        val geometry = AiInferenceGeometry.letterbox(720, 1280, 1024)
        assertEquals(576, geometry.contentWidth)
        assertEquals(1024, geometry.contentHeight)
        assertEquals(0.8f, geometry.scale, 1e-5f)
    }

    @Test
    fun `SAM letterbox preserves landscape aspect ratio`() {
        val geometry = AiInferenceGeometry.letterbox(1920, 1080, 1024)
        assertEquals(1024, geometry.contentWidth)
        assertEquals(576, geometry.contentHeight)
    }

    @Test
    fun `upscale tile overlap is split evenly without a seam gap`() {
        val crop = AiInferenceGeometry.tileCropPixels(overlapSourcePixels = 16, scaleFactor = 4)
        val strideOutput = (128 - 16) * 4
        val firstTileEnd = 128 * 4 - crop
        val nextTileStart = (128 - 16) * 4 + crop
        assertEquals(strideOutput, firstTileEnd + crop)
        assertEquals(firstTileEnd, nextTileStart)
    }

    @Test
    fun `mask resampling uses only the unpadded decoder region`() {
        assertEquals(0f, AiInferenceGeometry.sampleMaskCoordinate(0, 576, 144), 1e-5f)
        assertEquals(143f, AiInferenceGeometry.sampleMaskCoordinate(575, 576, 144), 1e-5f)
    }
}
