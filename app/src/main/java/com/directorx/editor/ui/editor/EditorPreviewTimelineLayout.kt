package com.directorx.editor.ui.editor

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeightIn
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
    preferredHeight: Dp = timelineMaxHeight,
): Modifier {
    // In whole-editor scroll mode the parent owns vertical scrolling. Let the
    // timeline grow to its full track content instead of clipping track headers
    // at timelineMaxHeight; the 48dp controls must remain fully laid out.
    val boundedHeight = preferredHeight.coerceIn(timelineMinHeight, timelineMaxHeight)
    // A stable viewport keeps the preview responsive while track rows scroll internally.
    val heightConstraint = Modifier.requiredHeightIn(
        min = boundedHeight,
        max = boundedHeight,
    )
    return fillMaxWidth().then(heightConstraint)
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
