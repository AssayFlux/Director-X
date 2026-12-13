package com.directorx.editor.ui.editor

/**
 * Resizable bottom editor sheet. Its top edge is the user-controlled boundary
 * between the preview and options; the cap always leaves a usable preview area.
 */
internal object EditorPanelBoundaryPolicy {
    const val INITIAL_HEIGHT_FRACTION = 0.40f
    const val MIN_HEIGHT_FRACTION = 0.22f
    const val MAX_HEIGHT_FRACTION = 0.78f
    const val RESIZE_HANDLE_HEIGHT_DP = 48

    fun clampFraction(heightFraction: Float): Float =
        heightFraction.coerceIn(MIN_HEIGHT_FRACTION, MAX_HEIGHT_FRACTION)

    fun heightDp(availableHeightDp: Int, heightFraction: Float): Int {
        val available = availableHeightDp.coerceAtLeast(1)
        val minHeight = minOf(RESIZE_HANDLE_HEIGHT_DP * 3, available)
        val maxHeight = maxOf(minHeight, (available * MAX_HEIGHT_FRACTION).toInt())
        return (available * clampFraction(heightFraction)).toInt().coerceIn(minHeight, maxHeight)
    }
}
