package com.directorx.editor.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

class BottomSheetSlotBoundaryTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lazyPanelContentReceivesFinitePreviewSafeConstraints() {
        composeRule.setContent {
            Box(Modifier.size(360.dp, 800.dp)) {
                BottomSheetSlot(
                    visible = true,
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    LazyColumn(Modifier.fillMaxWidth().testTag("bounded-lazy-list")) {
                        items((0 until 80).toList()) { index -> Text("Option $index") }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val boundary = composeRule.onNodeWithTag("editor-bottom-sheet-boundary")
            .fetchSemanticsNode()
        val list = composeRule.onNodeWithTag("bounded-lazy-list").fetchSemanticsNode()
        val maximumHeightPx = with(composeRule.density) { 320.dp.toPx() }
        assertTrue(
            "Bottom sheet must stay within its preview-safe height boundary",
            boundary.size.height <= maximumHeightPx
        )
        assertTrue("Lazy panel content must remain present", list.size.height > 0)
    }
    @Test
    fun draggingBoundaryUpAllocatesMoreSpaceToOptions() {
        composeRule.setContent {
            Box(Modifier.size(360.dp, 800.dp)) {
                BottomSheetSlot(
                    visible = true,
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    LazyColumn(Modifier.fillMaxWidth().testTag("bounded-lazy-list")) {
                        items((0 until 80).toList()) { index -> Text("Option $index") }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val boundary = composeRule.onNodeWithTag("editor-bottom-sheet-boundary")
        val initialHeight = boundary.fetchSemanticsNode().size.height
        composeRule.onNodeWithTag("editor-bottom-sheet-resize-handle")
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val resizedHeight = boundary.fetchSemanticsNode().size.height
        assertTrue(
            "Dragging the boundary upward must allocate more height to editing options",
            resizedHeight > initialHeight,
        )
    }

}
