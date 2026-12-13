package com.directorx.editor.ui.editor

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The phone editor gives the preview the flexible column slot. In short/large-text
 * windows the preview uses a dedicated scrollable slot sized to at least its measured
 * minimum, so transport controls cannot be clipped by contradictory constraints.
 * The timeline remains bounded only when the outer editor column does not own scrolling.
 * Keeping these modifiers in the production layout seam lets Compose tests exercise
 * the actual sizing contract without reading EditorScreen.kt.
 */
internal fun ColumnScope.editorPreviewModifier(
    immersivePreview: Boolean,
    previewMinHeight: Dp,
    scrollable: Boolean = false,
    scrollableHeight: Dp = 240.dp,
): Modifier = when {
    immersivePreview -> Modifier.fillMaxSize()
    scrollable -> Modifier
        .fillMaxWidth()
        // The fixed scroll slot is only a baseline. At large font scales the
        // measured preview minimum can exceed it; applying heightIn(min) after
        // height() creates conflicting constraints and clips the transport row.
        // Reserve the larger height so every 48dp preview control stays visible.
        .height(maxOf(scrollableHeight, previewMinHeight))
    else -> Modifier
        .fillMaxWidth()
        .weight(1f)
        .heightIn(min = previewMinHeight)
}

internal fun Modifier.editorTimelineModifier(
    timelineMinHeight: Dp,
    timelineMaxHeight: Dp,
    scrollable: Boolean = false,
): Modifier = if (scrollable) {
    // In large-text/short-window mode the outer editor column owns scrolling.
    // Do not cap the timeline here: clipping its toolbar/track controls creates
    // partially visible touch targets and makes them fail accessibility checks.
    fillMaxWidth().heightIn(min = timelineMinHeight)
} else {
    fillMaxWidth().heightIn(
        min = timelineMinHeight,
        max = timelineMaxHeight,
    )
}
