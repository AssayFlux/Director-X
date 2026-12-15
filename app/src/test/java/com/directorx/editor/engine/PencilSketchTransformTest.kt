package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PencilSketchTransformTest {

    @Test
    fun outputIsGrayscaleAndPreservesSourceAlpha() {
        val source = IntArray(9) { 0x804080c0.toInt() }

        val output = renderPencilSketchPixels(source, width = 3, height = 3)

        assertEquals(source.size, output.size)
        output.forEach { pixel ->
            assertEquals(0x80, (pixel ushr 24) and 0xff)
            assertEquals((pixel ushr 16) and 0xff, (pixel ushr 8) and 0xff)
            assertEquals((pixel ushr 8) and 0xff, pixel and 0xff)
        }
    }

    @Test
    fun strongLuminanceBoundaryProducesDarkerGraphiteThanFlatRegion() {
        val source = IntArray(25) { index ->
            val x = index % 5
            val value = if (x < 2) 0 else 255
            (0xff shl 24) or (value shl 16) or (value shl 8) or value
        }

        val output = renderPencilSketchPixels(source, width = 5, height = 5)
        val flatPaper = output[0] and 0xff
        val boundaryStroke = output[2] and 0xff

        assertTrue("edge should create a visible graphite stroke", boundaryStroke < flatPaper)
    }

    @Test
    fun reportsCompletedRowsInOrder() {
        val completedRows = mutableListOf<Int>()

        renderPencilSketchPixels(
            source = IntArray(12) { 0xff808080.toInt() },
            width = 3,
            height = 4,
            onRowCompleted = completedRows::add
        )

        assertEquals(listOf(1, 2, 3, 4), completedRows)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPixelArrayWithWrongDimensions() {
        renderPencilSketchPixels(intArrayOf(0), width = 2, height = 2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDimensionsThatOverflowPixelCount() {
        renderPencilSketchPixels(intArrayOf(0), width = Int.MAX_VALUE, height = 2)
    }
}
