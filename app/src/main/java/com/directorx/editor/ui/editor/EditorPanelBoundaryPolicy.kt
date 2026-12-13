package com.directorx.editor.ui.editor

/**
 * Bottom editor sheets must leave a useful preview area visible.
 * Oversized option panels become internally scrollable instead of expanding over
 * the preview. The limit is based on the safe available window height.
 */
internal object EditorPanelBoundaryPolicy {
    private const val MAX_HEIGHT_FRACTION = 0.48f

    fun maxHeightDp(availableHeightDp: Int): Int =
        (availableHeightDp.coerceAtLeast(0) * MAX_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
}
