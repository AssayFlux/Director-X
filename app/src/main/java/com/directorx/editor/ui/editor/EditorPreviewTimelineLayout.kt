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
    // Let the timeline measure at its natural content height; applying the
    // normal max-height here clips the toolbar's 48dp controls inside the
    // scroll viewport and makes their actual accessibility bounds too small.
    fillMaxWidth().heightIn(min = timelineMinHeight)
} else {
    fillMaxWidth().heightIn(
        min = timelineMinHeight,
        max = timelineMaxHeight,
    )
}

/**
 * Switch to a vertically scrollable editor slot before a short phone window
 * can compress the timeline's 48dp interactive controls.
 */
internal fun shouldScrollEditorContent(
    immersivePreview: Boolean,
    availableEditorHeight: Dp,
    minimumEditorContentHeight: Dp,
    fontScale: Float,
    isPhoneWindow: Boolean = false,
): Boolean = !immersivePreview && (
    fontScale >= 1.5f ||
        availableEditorHeight < minimumEditorContentHeight ||
        (isPhoneWindow && availableEditorHeight < 1_000.dp)
)
