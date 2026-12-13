package com.directorx.editor.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorPanelBoundaryPolicyTest {
    @Test
    fun initialHeightKeepsPreviewAndOptionsUsable() {
        assertEquals(320, EditorPanelBoundaryPolicy.heightDp(800, 0.40f))
        assertEquals(240, EditorPanelBoundaryPolicy.heightDp(600, 0.40f))
    }

    @Test
    fun dragFractionIsClampedToKeepBothAreasUsable() {
        assertEquals(0.22f, EditorPanelBoundaryPolicy.clampFraction(-1f))
        assertEquals(0.78f, EditorPanelBoundaryPolicy.clampFraction(2f))
        assertEquals(624, EditorPanelBoundaryPolicy.heightDp(800, 0.90f))
    }

    @Test
    fun shortWindowStillKeepsResizeHandleUsable() {
        assertEquals(96, EditorPanelBoundaryPolicy.heightDp(100, 0.22f))
    }
}
