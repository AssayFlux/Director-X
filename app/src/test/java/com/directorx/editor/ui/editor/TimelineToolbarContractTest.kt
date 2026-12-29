package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TimelineToolbarContractTest {

    @Test
    fun `selected clips expose a destructive delete toolbar action`() {
        val toolbar = locate("app/src/main/java/com/directorx/editor/ui/editor/TimelineToolbar.kt").readText()
        val chrome = locate("app/src/main/java/com/directorx/editor/ui/editor/TimelineChrome.kt").readText()
        val screen = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorScreen.kt").readText()

        assertTrue(toolbar.contains("if (selectedClipId != null)"))
        assertTrue(toolbar.contains("icon = Icons.Default.Delete"))
        assertTrue(toolbar.contains("destructive = true"))
        assertTrue(toolbar.contains("onClick = onDeleteSelectedClip"))
        assertTrue(chrome.contains("val actionAccent = if (destructive) colors.danger else colors.accent"))
        assertTrue(screen.contains("onDeleteSelectedClip = viewModel::deleteSelectedClip"))
    }

    @Test
    fun `timeline resize handle is above timeline and hidden while locked`() {
        val screen = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorScreen.kt").readText()
        val timeline = locate("app/src/main/java/com/directorx/editor/ui/editor/Timeline.kt").readText()

        val handleIndex = screen.indexOf("editor-timeline-resize-handle")
        val timelineIndex = screen.indexOf("Timeline(", handleIndex)
        assertTrue("Resize handle must be rendered before the timeline.", handleIndex >= 0 && timelineIndex > handleIndex)
        assertTrue("Resize handle must only render while unlocked.", screen.contains("timelineMaxHeight > timelineMinHeight && !isTimelineResizeLocked"))
        assertTrue("Resize drag must update the preferred timeline height.", screen.contains("preferredTimelineHeightDp + deltaDp"))
        assertTrue("Track header must not contain the resize lock control.", !timeline.contains("timeline-resize-lock"))
    }

    @Test
    fun `timeline resize lock is available in the overflow menu`() {
        val menu = locate("app/src/main/java/com/directorx/editor/ui/editor/TimelineToolbarOverflowMenu.kt").readText()
        val toolbar = locate("app/src/main/java/com/directorx/editor/ui/editor/TimelineToolbar.kt").readText()

        assertTrue(menu.contains("timeline-resize-lock"))
        assertTrue(menu.contains("Unlock timeline resizing"))
        assertTrue(menu.contains("Lock timeline resizing"))
        assertTrue(toolbar.contains("isTimelineResizeLocked = isTimelineResizeLocked"))
        assertTrue(toolbar.contains("onToggleTimelineResizeLock = onToggleTimelineResizeLock"))
    }

    @Test
    fun timelineResizeHandleExposesAccessibleActionsAndA48DpTouchTarget() {
        val screen = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorScreen.kt").readText()

        assertTrue(screen.contains(".height(48.dp)"))
        assertTrue(screen.contains("CustomAccessibilityAction(increaseTimelineLabel)"))
        assertTrue(screen.contains("CustomAccessibilityAction(decreaseTimelineLabel)"))
        assertTrue(screen.contains("stateDescription = timelineResizeStateDescription"))
        assertTrue(screen.contains("preferredTimelineHeightDp + 32.dp"))
        assertTrue(screen.contains("preferredTimelineHeightDp - 32.dp"))
    }

    private fun locate(relativePath: String): File {
        return listOf(File(relativePath), File("../$relativePath"))
            .firstOrNull(File::exists)
            ?: error("$relativePath not found")
    }
}
