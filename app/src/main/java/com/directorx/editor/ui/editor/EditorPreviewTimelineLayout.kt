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
 * The phone editor gives the preview the flexible column slot. The timeline is
 * deliberately bounded so a large track stack cannot push the tool rail away.
 * Keeping these modifiers in the production layout seam lets Compose tests
 * exercise the actual sizing contract without reading EditorScreen.kt.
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
    // Do not apply a maximum height here: the toolbar's 48dp clickable nodes
    // and the track controls must be measured at their full size. The previous
    // maxHeight clipped those descendants to 22–33dp on API 35–37 even though
    // the toolbar itself requested 56dp.
    fillMaxWidth().heightIn(min = timelineMinHeight)
} else {
    fillMaxWidth().heightIn(
        min = timelineMinHeight,
        max = timelineMaxHeight,
    )
}
