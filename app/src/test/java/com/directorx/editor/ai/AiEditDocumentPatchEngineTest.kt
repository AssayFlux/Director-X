package com.directorx.editor.ai

import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.Project
import com.directorx.editor.model.TextOverlay
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEditDocumentPatchEngineTest {
    private fun track(id: String, index: Int, muted: Boolean = false) =
        Track(id = id, type = TrackType.VIDEO, index = index, isMuted = muted)

    @Test
    fun diffContainsOnlyChangedTracksAndOverlays() {
        val project = Project(id = "project-1", name = "Keep this name")
        val unchanged = track("unchanged", 0)
        val changed = track("changed", 1)
        val removed = track("removed", 2)
        val base = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(unchanged, changed, removed),
            listOf(TextOverlay(id = "caption-1", text = "Old caption")),
        )
        val target = ProjectDocumentApplicator.fromTimelineExchange(
            project.copy(durationMs = 5_000L, version = 2),
            listOf(unchanged, changed.copy(isMuted = true), track("added", 2)),
            listOf(TextOverlay(id = "caption-1", text = "Updated caption")),
        )

        val patch = AiEditDocumentPatchEngine.diff(base, target, "revision-1", "patch-1")

        assertEquals(listOf("changed", "added"), patch.upsertTracks.map { it.id }.sorted())
        assertEquals(setOf("removed"), patch.removeTrackIds)
        assertEquals(listOf("caption-1"), patch.upsertTextOverlays.map { it.id })
        assertTrue(patch.removeTextOverlayIds.isEmpty())
    }

    @Test
    fun applyPreservesUnchangedProjectDataAndAppliesOnlyPatch() {
        val project = Project(id = "project-1", name = "Keep this name", notes = "Keep notes")
        val unchanged = track("unchanged", 0)
        val base = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(unchanged, track("old", 1)),
            listOf(TextOverlay(id = "caption-1", text = "Old")),
        )
        val target = ProjectDocumentApplicator.fromTimelineExchange(
            project.copy(durationMs = 8_000L, version = 2),
            listOf(unchanged, track("new", 1)),
            listOf(TextOverlay(id = "caption-2", text = "New")),
        )
        val patch = AiEditDocumentPatchEngine.diff(base, target, "revision-1", "patch-2")

        val applied = AiEditDocumentPatchEngine.apply(base, patch, "revision-1")

        assertEquals("Keep this name", applied.project.name)
        assertEquals("Keep notes", applied.project.notes)
        assertEquals(8_000L, applied.project.durationMs)
        assertEquals(listOf("unchanged", "new"), applied.state.tracks.map { it.id })
        assertEquals("New", applied.state.textOverlays.single().text)
        assertNotEquals(base.project.version, applied.project.version)
    }

    @Test
    fun staleRevisionIsRejectedBeforeMutation() {
        val project = Project(id = "project-1")
        val base = ProjectDocumentApplicator.fromTimelineExchange(project, listOf(track("one", 0)))
        val target = ProjectDocumentApplicator.fromTimelineExchange(
            project.copy(durationMs = 2_000L),
            listOf(track("one", 0, muted = true)),
        )
        val patch = AiEditDocumentPatchEngine.diff(base, target, "revision-1", "patch-3")

        assertThrows(IllegalArgumentException::class.java) {
            AiEditDocumentPatchEngine.apply(base, patch, "revision-2")
        }
    }

    @Test
    fun patchCannotTargetAnotherProject() {
        val base = ProjectDocumentApplicator.fromTimelineExchange(
            Project(id = "project-1"),
            listOf(track("one", 0)),
        )
        val target = ProjectDocumentApplicator.fromTimelineExchange(
            Project(id = "project-2", durationMs = 2_000L),
            listOf(track("one", 0, muted = true)),
        )
        assertThrows(IllegalArgumentException::class.java) {
            AiEditDocumentPatchEngine.diff(base, target, "revision-1", "patch-4")
        }
    }
}
