package com.directorx.editor.ai

/** Small, deterministic frame-difference primitive used for bounded shot-boundary hints. */
object SceneChangeAnalyzer {
    fun meanAbsoluteDifference(previous: IntArray, current: IntArray): Float {
        require(previous.isNotEmpty() && previous.size == current.size) {
            "Scene samples must be non-empty and have matching dimensions"
        }
        var difference = 0L
        for (index in previous.indices) {
            require(previous[index] in 0..255 && current[index] in 0..255) {
                "Scene luma samples must be 8-bit values"
            }
            difference += kotlin.math.abs(previous[index] - current[index]).toLong()
        }
        return difference.toFloat() / (previous.size * 255f)
    }
}
