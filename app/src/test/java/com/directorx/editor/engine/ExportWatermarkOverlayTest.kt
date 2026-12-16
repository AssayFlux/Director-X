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
    fun freeBrandWatermarkStaysInsideSameBottomRightSafeAreaAcrossAspectRatios() {
        val aspectRatios = listOf(
            1920 to 1080, // 16:9 landscape
            1080 to 1920, // 9:16 portrait
            1080 to 1080, // square
            1080 to 1350, // 4:5 portrait
            2560 to 1080, // ultrawide
        )

        aspectRatios.forEach { (width, height) ->
            val targetWidth = minOf(
                (width * 0.24f).toInt(),
                (height * 0.16f * 1920f / 336f).toInt(),
            ).coerceAtLeast(1)
            val targetHeight = (336f * targetWidth / 1920f).toInt().coerceAtLeast(1)
            val (anchorX, anchorY) = ExportWatermarkOverlay.brandOverlayAnchor(
                width, height, targetWidth, targetHeight
            )

            val left = (anchorX - targetWidth.toFloat() / width) / 2f + 0.5f
            val right = (anchorX + targetWidth.toFloat() / width) / 2f + 0.5f
            val top = 0.5f - (anchorY + targetHeight.toFloat() / height) / 2f
            val bottom = 0.5f - (anchorY - targetHeight.toFloat() / height) / 2f

            assertTrue("left edge must remain inside frame for $width x $height", left >= 0f)
            assertTrue("right edge must retain 4% safe margin for $width x $height", right <= 0.96f + 0.001f)
            assertTrue("top edge must remain inside frame for $width x $height", top >= 0f)
            assertTrue("bottom edge must retain 4% safe margin for $width x $height", bottom <= 0.96f + 0.001f)
            assertTrue("mark must stay in bottom-right quadrant for $width x $height", left > 0.5f && bottom > 0.5f)
        }
    }

    @Test
    fun freeBrandWatermarkContainsOfficialLogoAndDirectorXWordmark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = ExportWatermarkOverlay.createBrandBitmap(context)

        try {
            assertEquals(1920, bitmap.width)
            assertEquals(336, bitmap.height)
            assertEquals("watermark canvas must remain transparent", 0, Color.alpha(bitmap.getPixel(320, 56)))

            val logoPixels = (36 until 486).sumOf { x ->
                (36 until 300).count { y ->
                    val pixel = bitmap.getPixel(x, y)
                    Color.alpha(pixel) > 180 &&
                        (Color.red(pixel) > 35 || Color.green(pixel) > 35 || Color.blue(pixel) > 35)
                }
            }
            assertTrue("official logo resource must be drawn into the watermark", logoPixels > 100)

            val wordmarkPixels = (600 until 1880).sumOf { x ->
                (36 until 300).count { y ->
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
