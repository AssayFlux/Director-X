package com.directorx.editor.engine.segmentation

/**
 * Small per-renderer temporal alpha stabilizer. It blends a limited amount of
 * the previous matte only for forward-adjacent frames; seeks, reverse playback,
 * dimension changes and timestamp gaps reset history to avoid ghost trails.
 */
internal class TemporalMatteSmoother(
    private val previousFrameWeight: Float = 0.20f,
    private val maximumFrameGapUs: Long = 150_000L,
) {
    private var previousMask: ByteArray? = null
    private var previousWidth: Int = 0
    private var previousHeight: Int = 0
    private var previousPresentationTimeUs: Long = -1L

    init {
        require(previousFrameWeight in 0f..0.5f)
        require(maximumFrameGapUs > 0L)
    }

    @Synchronized
    fun smooth(result: SegmentationResult, presentationTimeUs: Long): SegmentationResult {
        val previous = previousMask
        val adjacent = previous != null &&
            previousWidth == result.width &&
            previousHeight == result.height &&
            previous.size == result.mask.size &&
            presentationTimeUs > previousPresentationTimeUs &&
            presentationTimeUs - previousPresentationTimeUs <= maximumFrameGapUs

        val next = if (!adjacent) {
            result.mask.copyOf()
        } else {
            val currentWeight = 1f - previousFrameWeight
            ByteArray(result.mask.size) { index ->
                val current = result.mask[index].toInt() and 0xFF
                val prior = previous!![index].toInt() and 0xFF
                (current * currentWeight + prior * previousFrameWeight)
                    .toInt().coerceIn(0, 255).toByte()
            }
        }

        previousMask = next.copyOf()
        previousWidth = result.width
        previousHeight = result.height
        previousPresentationTimeUs = presentationTimeUs
        return result.copy(mask = next)
    }

    @Synchronized
    fun reset() {
        previousMask = null
        previousWidth = 0
        previousHeight = 0
        previousPresentationTimeUs = -1L
    }
}
