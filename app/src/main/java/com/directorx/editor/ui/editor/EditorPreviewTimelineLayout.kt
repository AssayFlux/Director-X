package com.directorx.editor.ui.editor

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeightIn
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

@Suppress("UNUSED_PARAMETER")
internal fun Modifier.editorTimelineModifier(
    timelineMinHeight: Dp,
    timelineMaxHeight: Dp,
    scrollable: Boolean = false,
): Modifier {
    // A normal heightIn can be squeezed below its minimum when an ancestor
    // reports a short max-height (for example, during edge-to-edge/large-font
    // measurement). That clips the toolbar's 48dp hit targets to the remaining
    // pixels even though the timeline policy reserved a full viewport. The
    // editor switches its outer column to vertical scrolling when this minimum
    // cannot fit, so the timeline itself must keep the required height.
    return fillMaxWidth().requiredHeightIn(
        min = timelineMinHeight,
        max = timelineMaxHeight,
    )
}


/**
 * The root decor height can include edge-to-edge system bars and overstate the
 * height available to the editor's content column. Configuration height is the
 * app window's current resizable height, so callers should pass the smaller of
 * the two measurements. Large accessibility fonts always use the scroll layout:
 * keeping a weighted preview inside a fixed-height column otherwise compresses
 * transport and timeline targets on API 35/36/37.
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
