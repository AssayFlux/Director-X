package com.directorx.editor.engine

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SegmentationMaskVectorizerTest {

    @Test
    fun binaryObjectMaskBecomesNormalizedEditablePolygon() {
        val mask = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        try {
            val pixels = IntArray(32 * 24) { Color.BLACK }
            for (y in 5..18) for (x in 7..24) pixels[y * 32 + x] = Color.WHITE
            mask.setPixels(pixels, 0, 32, 0, 0, 32, 24)

            val polygon = requireNotNull(SegmentationMaskVectorizer.toNormalizedPolygon(mask))

            assertTrue("A closed object contour needs at least three points", polygon.size >= 3)
            assertTrue(polygon.all { it.x in 0f..1f && it.y in 0f..1f })
            assertTrue(polygon.minOf { it.x } <= 0.25f)
            assertTrue(polygon.maxOf { it.x } >= 0.75f)
            assertTrue(polygon.minOf { it.y } <= 0.25f)
            assertTrue(polygon.maxOf { it.y } >= 0.75f)
        } finally {
            mask.recycle()
        }
    }

    @Test
    fun vectorizerKeepsLargestConnectedObjectComponent() {
        val mask = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            val pixels = IntArray(32 * 32) { Color.BLACK }
            for (y in 3..26) for (x in 4..27) pixels[y * 32 + x] = Color.WHITE
            pixels[0] = Color.WHITE
            pixels[1] = Color.WHITE
            mask.setPixels(pixels, 0, 32, 0, 0, 32, 32)

            val polygon = requireNotNull(SegmentationMaskVectorizer.toNormalizedPolygon(mask))

            assertTrue(polygon.size >= 3)
            assertTrue(polygon.minOf { it.x } >= 0.05f)
            assertTrue(polygon.minOf { it.y } >= 0.05f)
            assertTrue(polygon.maxOf { it.x } <= 0.95f)
            assertTrue(polygon.maxOf { it.y } <= 0.95f)
        } finally {
            mask.recycle()
        }
    }
}
