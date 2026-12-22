package com.directorx.editor.engine

import kotlin.math.roundToInt

/**
 * Pure geometry shared by model preprocessing/postprocessing. Keeping these
 * transforms separate from ONNX sessions makes aspect-ratio and tile-seam
 * behavior deterministic and unit-testable on every host platform.
 */
internal object AiInferenceGeometry {
    data class Letterbox(
        val scale: Float,
        val contentWidth: Int,
        val contentHeight: Int,
    )

    fun letterbox(width: Int, height: Int, targetSize: Int): Letterbox {
        require(width > 0 && height > 0 && targetSize > 0)
        val scale = targetSize.toFloat() / maxOf(width, height)
        return Letterbox(
            scale = scale,
            contentWidth = (width * scale).roundToInt().coerceIn(1, targetSize),
            contentHeight = (height * scale).roundToInt().coerceIn(1, targetSize),
        )
    }

    fun tileCropPixels(overlapSourcePixels: Int, scaleFactor: Int): Int {
        require(overlapSourcePixels >= 0 && overlapSourcePixels % 2 == 0)
        require(scaleFactor > 0)
        return (overlapSourcePixels / 2) * scaleFactor
    }

    fun sampleMaskCoordinate(outputIndex: Int, outputSize: Int, contentSize: Int): Float {
        require(outputIndex in 0 until outputSize && outputSize > 0 && contentSize > 0)
        return (((outputIndex + 0.5f) * contentSize / outputSize) - 0.5f)
            .coerceIn(0f, (contentSize - 1).toFloat())
    }
}
