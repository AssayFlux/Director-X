package com.directorx.editor.engine

import com.directorx.editor.model.EffectType
import kotlin.math.floor

/** Runtime rules shared by the preview composition builder and its tests. */
internal object PreviewRenderPolicy {
    /** Clip transitions are part of the live composition as well as the export render. */
    @Suppress("UNUSED_PARAMETER")
    fun includesTransitions(previewMode: Boolean): Boolean = true

    /** MediaPipe background removal runs in both preview and export. */
    @Suppress("UNUSED_PARAMETER")
    fun includesEffect(effectType: EffectType, previewMode: Boolean): Boolean = true
}

/** A preview player with a failed decoder is just as unusable as an ended compositor. */
internal fun shouldReplacePreviewPlayer(graphInputEnded: Boolean, playerHasError: Boolean): Boolean =
    graphInputEnded || playerHasError

/**
 * Downscales a project canvas for live preview without changing its orientation or
 * materially changing its aspect ratio. Media3 preview surfaces stay bounded to
 * an HD-sized raster even when the project canvas is custom or 4K/8K.
 */
internal fun fitPreviewOutputDimensions(
    sourceWidth: Int,
    sourceHeight: Int,
    maxWidth: Int = 1_280,
    maxHeight: Int = 720,
): Pair<Int, Int> {
    require(sourceWidth >= 2 && sourceHeight >= 2) { "Preview source dimensions must be positive" }
    require(maxWidth >= 2 && maxHeight >= 2) { "Preview bounds must be positive" }
    val scale = minOf(
        1.0,
        maxWidth.toDouble() / sourceWidth.toDouble(),
        maxHeight.toDouble() / sourceHeight.toDouble(),
    )
    fun evenDimension(source: Int, maximum: Int): Int {
        val scaled = floor(source.toDouble() * scale).toInt().coerceAtLeast(2)
        val even = scaled - scaled % 2
        val evenMaximum = maximum - maximum % 2
        return even.coerceAtMost(evenMaximum).coerceAtLeast(2)
    }
    return evenDimension(sourceWidth, maxWidth) to evenDimension(sourceHeight, maxHeight)
}
