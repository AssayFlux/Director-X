package com.directorx.editor.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorPanelBoundaryPolicyTest {
    @Test
    fun bottomSheetsNeverConsumeMoreThanFortyEightPercentOfAvailableHeight() {
        assertEquals(144, EditorPanelBoundaryPolicy.maxHeightDp(360))
        assertEquals(240, EditorPanelBoundaryPolicy.maxHeightDp(600))
        assertEquals(360, EditorPanelBoundaryPolicy.maxHeightDp(900))
    }

    @Test
    fun zeroHeightWindowStillReturnsPositiveConstraint() {
        assertEquals(1, EditorPanelBoundaryPolicy.maxHeightDp(0))
    }
}
