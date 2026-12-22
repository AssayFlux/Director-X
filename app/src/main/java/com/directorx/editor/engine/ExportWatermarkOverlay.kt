package com.directorx.editor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.directorx.editor.R
import com.directorx.editor.engine.AppLog
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings
import com.directorx.editor.model.Watermark
import com.directorx.editor.model.WatermarkPosition

/**
 * Brand-watermark overlay applied across every clip during export. Decodes
 * the user's image once in `load()`, scales it to the requested percentage
 * of the output frame width, then hands it to Media3 as a static
 * `BitmapOverlay`. Position maps to normalised anchor coordinates
 * (see [overlayAnchorFor]) so the same watermark lands consistently across
 * every resolution / aspect ratio.
 *
 * The built-in Free-tier watermark uses only the Director X wordmark on a
 * fully transparent canvas. The app icon is intentionally excluded.
 *
 * Failure modes are intentionally silent + non-fatal: a missing or corrupt
 * image resolves to a 1×1 transparent bitmap so the overlay effect still
 * attaches cleanly (no broken GL pipeline) but contributes nothing visible.
 * Callers can check the returned `bitmap.width == 1 && .height == 1` if they
 * want to surface a warning.
 */
@UnstableApi
internal object ExportWatermarkOverlay {

    private const val TAG = "ExportWatermarkOverlay"
    private const val TRANSPARENT_PLACEHOLDER_PX = 1

    /**
     * Build a Media3 BitmapOverlay for the given watermark spec. Returns null
     * when the watermark's bitmap can't be loaded — caller should treat null
     * as "no watermark for this export" rather than erroring out the whole
     * render, since the user's brand asset being unreadable is a
     * user-facing content issue, not an engine failure.
     */
    fun create(
        context: Context,
        watermark: Watermark,
        outputFrameWidth: Int
    ): BitmapOverlay? {
        val bitmap = loadBitmap(context, watermark.sourceUri) ?: return null
        // Scale the watermark to the requested % of the *output* width. Using
        // output width (not input) means the watermark visually occupies the
        // same fraction of the final video regardless of source resolution
        // variation across clips.
        val targetWidth = (outputFrameWidth * watermark.scalePercent / 100)
            .coerceAtLeast(1)
        val scale = targetWidth.toFloat() / bitmap.width.toFloat()
        val scaled = if (scale != 1f) {
            HdrBitmapOverlaySupport.scalePreservingGainMap(bitmap, scale)
        } else bitmap

        val settings = StaticOverlaySettings.Builder()
            .setAlphaScale(watermark.opacity)
            .setOverlayFrameAnchor(0f, 0f)  // bitmap's own center
            .setBackgroundFrameAnchor(
                overlayAnchorXFor(watermark.position),
                overlayAnchorYFor(watermark.position)
            )
            .build()
        return BitmapOverlay.createStaticBitmapOverlay(scaled, settings)
    }

    internal fun createBrandBitmap(context: Context): Bitmap {
        return requireNotNull(
            BitmapFactory.decodeResource(
                context.resources,
                R.drawable.directorx_watermark,
                BitmapFactory.Options().apply { inScaled = false },
            )
        ) { "Generated Director X watermark resource is missing or invalid." }
    }

    fun createBrand(
        context: Context,
        outputFrameWidth: Int,
        outputFrameHeight: Int,
    ): BitmapOverlay {
        require(outputFrameWidth > 0 && outputFrameHeight > 0) {
            "A Free-tier branded export requires valid output dimensions."
        }
        val bitmap = createBrandBitmap(context)
        // Keep a consistent visual size while respecting both dimensions. The
        // transparent wordmark master is 1920x336 (5.714:1), rendered at up to
        // 24% of frame width and 16% of frame height for every aspect ratio.
        val targetWidth = (outputFrameWidth * 0.24f)
            .toInt()
            .coerceAtLeast(1)
            .coerceAtMost((outputFrameHeight * 0.16f * 1920f / 336f).toInt().coerceAtLeast(1))
        val targetHeight = (336f * targetWidth / 1920f).toInt().coerceAtLeast(1)
        val scaled = if (targetWidth == bitmap.width && targetHeight == bitmap.height) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true).also { bitmap.recycle() }
        }
        val (anchorX, anchorY) = brandOverlayAnchor(
            outputFrameWidth, outputFrameHeight, targetWidth, targetHeight
        )
        val settings = StaticOverlaySettings.Builder()
            .setAlphaScale(0.78f)
            .setOverlayFrameAnchor(0f, 0f)
            .setBackgroundFrameAnchor(anchorX, anchorY)
            .build()
        return BitmapOverlay.createStaticBitmapOverlay(scaled, settings)
    }


    /**
     * Centers the overlay inside a fixed 4% right/bottom safe margin. Anchors
     * are computed from the actual scaled bitmap dimensions, not a hard-coded
     * point, so the complete mark remains inside landscape, square and portrait
     * frames without changing its corner placement.
     */
    internal fun brandOverlayAnchor(
        frameWidth: Int,
        frameHeight: Int,
        overlayWidth: Int,
        overlayHeight: Int,
    ): Pair<Float, Float> {
        require(frameWidth > 0 && frameHeight > 0 && overlayWidth > 0 && overlayHeight > 0)
        val rightMargin = 0.04f
        val bottomMargin = 0.04f
        val widthFraction = overlayWidth.toFloat() / frameWidth
        val heightFraction = overlayHeight.toFloat() / frameHeight
        return Pair(
            1f - 2f * rightMargin - widthFraction,
            -1f + 2f * bottomMargin + heightFraction,
        )
    }

    private fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to decode watermark ${uri.redacted()}", e)
            null
        }
    }

    // Media3 anchor coords: x ∈ [-1, 1] left→right, y ∈ [-1, 1] bottom→top
    // (OpenGL convention — +y is up). We offset slightly from the edges so the
    // watermark doesn't kiss the frame border; 0.85 ≈ 7.5% margin from the
    // nearest edge, which matches the most common professional guide-safe
    // placement.
    private fun overlayAnchorXFor(p: WatermarkPosition): Float = when (p) {
        WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> -0.85f
        WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> 0.85f
        WatermarkPosition.CENTER -> 0f
    }

    private fun overlayAnchorYFor(p: WatermarkPosition): Float = when (p) {
        WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> 0.85f
        WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> -0.85f
        WatermarkPosition.CENTER -> 0f
    }
}
