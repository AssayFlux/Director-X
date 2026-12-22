package com.directorx.editor.engine

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Maps a source frame into a fixed square MODNet input without changing its
 * aspect ratio. Padding is centered and the inverse mapping samples only the
 * original image region, so padding never appears in the returned matte.
 */
internal data class MattingInputGeometry(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val modelSize: Int,
    val contentLeft: Int,
    val contentTop: Int,
    val contentWidth: Int,
    val contentHeight: Int,
) {
    fun modelXForSourcePixel(x: Int): Float =
        contentLeft + ((x + 0.5f) * contentWidth / sourceWidth) - 0.5f

    fun modelYForSourcePixel(y: Int): Float =
        contentTop + ((y + 0.5f) * contentHeight / sourceHeight) - 0.5f

    companion object {
        fun create(sourceWidth: Int, sourceHeight: Int, modelSize: Int): MattingInputGeometry {
            require(sourceWidth > 0 && sourceHeight > 0 && modelSize > 0)
            val scale = min(modelSize.toFloat() / sourceWidth, modelSize.toFloat() / sourceHeight)
            val width = (sourceWidth * scale).roundToInt().coerceIn(1, modelSize)
            val height = (sourceHeight * scale).roundToInt().coerceIn(1, modelSize)
            return MattingInputGeometry(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                modelSize = modelSize,
                contentLeft = (modelSize - width) / 2,
                contentTop = (modelSize - height) / 2,
                contentWidth = width,
                contentHeight = height,
            )
        }
    }
}
