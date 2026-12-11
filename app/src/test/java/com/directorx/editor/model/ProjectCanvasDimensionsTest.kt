package com.directorx.editor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCanvasDimensionsTest {

    @Test
    fun acceptsEvenDimensionsWithinBoundsAndAspectLimits() {
        assertTrue(CanvasDimensions.isValid(1920, 1080))
        assertTrue(CanvasDimensions.isValid(1080, 1920))
        assertTrue(CanvasDimensions.isValid(2048, 2048))
        assertTrue(CanvasDimensions.isValid(8192, 2048))
        assertTrue(CanvasDimensions.isValid(2048, 8192))
        assertTrue(CanvasDimensions.isValid(192, 1080))
        assertTrue(CanvasDimensions.isValid(1080, 192))
        assertTrue(CanvasDimensions.isValid(2, 20))
        assertTrue(CanvasDimensions.isValid(20, 2))
    }

    @Test
    fun rejectsOddOutOfBoundsAndExtremeAspectDimensions() {
        assertFalse(CanvasDimensions.isValid(1919, 1080))
        assertFalse(CanvasDimensions.isValid(0, 1080))
        assertFalse(CanvasDimensions.isValid(8194, 2048))
        assertFalse(CanvasDimensions.isValid(8192, 2))
        assertFalse(CanvasDimensions.isValid(2, 8192))
        assertFalse(CanvasDimensions.isValid(198, 2000))
        assertFalse(CanvasDimensions.isValid(2000, 198))
    }

    @Test
    fun customProjectRequiresValidDimensions() {
        val project = Project(
            aspectRatio = AspectRatio.CUSTOM,
            customWidth = 2560,
            customHeight = 1440
        )
        assertEquals(CanvasDimensions(2560, 1440), project.canvasDimensions)
        assertThrows(IllegalArgumentException::class.java) {
            Project(aspectRatio = AspectRatio.CUSTOM, customWidth = 1921, customHeight = 1080)
        }
    }

    @Test
    fun acceptsFivePointThreeKCanvasRaster() {
        val project = Project(
            aspectRatio = AspectRatio.CUSTOM,
            customWidth = 5312,
            customHeight = 2988,
        )

        assertTrue(CanvasDimensions.isValid(5312, 2988))
        assertEquals(CanvasDimensions(5312, 2988), project.canvasDimensions)
    }

    @Test
    fun customCannotBeUsedAsGlobalProjectDefault() {
        assertEquals(
            AspectRatio.RATIO_16_9,
            resolveDefaultProjectAspectRatio(AspectRatio.CUSTOM)
        )
        assertEquals(
            AspectRatio.RATIO_9_16,
            resolveDefaultProjectAspectRatio(AspectRatio.RATIO_9_16)
        )
    }

    @Test
    fun legacyCustomDefaultCreatesValidPresetProject() {
        val project = Project(
            aspectRatio = resolveDefaultProjectAspectRatio(AspectRatio.CUSTOM)
        )

        assertEquals(AspectRatio.RATIO_16_9, project.aspectRatio)
        assertEquals(CanvasDimensions(1920, 1080), project.canvasDimensions)
    }

    @Test
    fun presetProjectStillUsesPresetResolution() {
        val project = Project(
            aspectRatio = AspectRatio.RATIO_9_16,
            resolution = Resolution.FHD_1080P
        )
        assertEquals(CanvasDimensions(1080, 1920), project.canvasDimensions)
    }
}
