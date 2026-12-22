package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MattingInputGeometryTest {
    @Test
    fun portraitInputIsCenteredAndLetterboxedWithoutStretching() {
        val geometry = MattingInputGeometry.create(1080, 1920, 512)
        assertEquals(288, geometry.contentWidth)
        assertEquals(512, geometry.contentHeight)
        assertEquals(112, geometry.contentLeft)
        assertEquals(0, geometry.contentTop)
        assertEquals(112f, geometry.modelXForSourcePixel(0), 0.51f)
        assertEquals(399f, geometry.modelXForSourcePixel(1079), 0.51f)
    }

    @Test
    fun landscapeInputIsCenteredAndLetterboxedWithoutStretching() {
        val geometry = MattingInputGeometry.create(1920, 1080, 512)
        assertEquals(512, geometry.contentWidth)
        assertEquals(288, geometry.contentHeight)
        assertEquals(0, geometry.contentLeft)
        assertEquals(112, geometry.contentTop)
        assertEquals(112f, geometry.modelYForSourcePixel(0), 0.51f)
        assertEquals(399f, geometry.modelYForSourcePixel(1079), 0.51f)
    }

    @Test
    fun squareInputUsesEntireModelInput() {
        val geometry = MattingInputGeometry.create(1024, 1024, 512)
        assertEquals(0, geometry.contentLeft)
        assertEquals(0, geometry.contentTop)
        assertEquals(512, geometry.contentWidth)
        assertEquals(512, geometry.contentHeight)
    }

    @Test
    fun extremeAspectRatiosRemainInsideModelBounds() {
        val geometry = MattingInputGeometry.create(1, 100_000, 512)
        assertTrue(geometry.contentWidth in 1..512)
        assertTrue(geometry.contentHeight in 1..512)
        assertTrue(geometry.contentLeft + geometry.contentWidth <= 512)
        assertTrue(geometry.contentTop + geometry.contentHeight <= 512)
    }
}
