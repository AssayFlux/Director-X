package com.directorx.editor.engine

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExportWatermarkOverlayTest {

    @Test
    fun freeBrandWatermarkContainsOfficialLogoAndDirectorXWordmark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = ExportWatermarkOverlay.createBrandBitmap(context)

        try {
            assertEquals(640, bitmap.width)
            assertEquals(112, bitmap.height)
            assertEquals("watermark canvas must remain transparent", 0, Color.alpha(bitmap.getPixel(320, 56)))

            val logoPixels = (12 until 162).sumOf { x ->
                (12 until 100).count { y ->
                    val pixel = bitmap.getPixel(x, y)
                    Color.alpha(pixel) > 180 &&
                        (Color.red(pixel) > 35 || Color.green(pixel) > 35 || Color.blue(pixel) > 35)
                }
            }
            assertTrue("official logo resource must be drawn into the watermark", logoPixels > 100)

            val wordmarkPixels = (180 until 630).sumOf { x ->
                (12 until 100).count { y ->
                    val pixel = bitmap.getPixel(x, y)
                    Color.alpha(pixel) > 180 &&
                        Color.red(pixel) > 180 &&
                        Color.green(pixel) > 180 &&
                        Color.blue(pixel) > 180
                }
            }
            assertTrue("DIRECTOR X wordmark must be drawn into the watermark", wordmarkPixels > 100)
        } finally {
            bitmap.recycle()
        }
    }
}
