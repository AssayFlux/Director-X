package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopSidebarOverlayContractTest {
    @Test
    fun landscapeProjectDrawerOverlaysWithoutResizingEditor() {
        val screen = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorScreen.kt").readText()
        assertTrue(screen.contains("isLandscapeDesktop"))
        assertTrue(screen.contains("slideInHorizontally"))
        assertTrue(screen.contains("slideOutHorizontally"))
        assertTrue(screen.contains("editor-desktop-sidebar-edge-handle"))
        assertTrue(screen.contains("isDesktopSidebarOnRight"))
        assertTrue(screen.contains("onToggleEdge = { isDesktopSidebarOnRight = !isDesktopSidebarOnRight }"))
        assertTrue(!screen.contains("start = desktopSidebarWidth"))
    }

    @Test
    fun sidebarKeepsProjectActionsAndProvidesCloseAndEdgeControls() {
        val sidebar = locate("app/src/main/java/com/directorx/editor/ui/editor/DesktopSidebar.kt").readText()
        assertTrue(sidebar.contains("QuickActionsBlock(viewModel = viewModel"))
        assertTrue(sidebar.contains("MediaLibraryBlock(viewModel = viewModel"))
        assertTrue(sidebar.contains("editor-desktop-sidebar-close"))
        assertTrue(sidebar.contains("editor-desktop-sidebar-move-edge"))
    }

    private fun locate(relativePath: String): File {
        var current = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        repeat(8) {
            val candidate = File(current, relativePath)
            if (candidate.isFile) return candidate
            current = current.parentFile ?: return@repeat
        }
        error("Could not locate $relativePath")
    }
}
