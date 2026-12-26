package com.directorx.editor.ui.editor

import com.directorx.editor.engine.MediaRelinkProbe
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaRelinkStateReconciliationTest {

    @Test
    fun dropsReportsForDeletedOrReplacedClips() {
        val reports = mapOf(
            "deleted" to MediaRelinkProbe.ClipRelinkReport(
                clipId = "deleted",
                sourceUri = "content://media/old",
                state = MediaRelinkProbe.RelinkState.MISSING,
            ),
            "relinked" to MediaRelinkProbe.ClipRelinkReport(
                clipId = "relinked",
                sourceUri = "content://media/old-relinked",
                state = MediaRelinkProbe.RelinkState.MISSING,
            ),
        )

        val actual = reconcileMediaRelinkReports(
            currentMediaSources = mapOf("relinked" to "content://media/new"),
            reports = reports,
        )

        assertEquals(emptyMap<String, MediaRelinkProbe.ClipRelinkReport>(), actual)
    }

    @Test
    fun preservesReportsOnlyWhenBothClipIdAndSourceStillMatch() {
        val missing = MediaRelinkProbe.ClipRelinkReport(
            clipId = "missing",
            sourceUri = "content://media/missing",
            state = MediaRelinkProbe.RelinkState.MISSING,
        )
        val available = MediaRelinkProbe.ClipRelinkReport(
            clipId = "available",
            sourceUri = "content://media/available",
            state = MediaRelinkProbe.RelinkState.OK,
        )

        val actual = reconcileMediaRelinkReports(
            currentMediaSources = mapOf(
                "missing" to "content://media/missing",
                "available" to "content://media/available",
                "new-split-clip" to "content://media/available",
            ),
            reports = mapOf("missing" to missing, "available" to available),
        )

        assertEquals(mapOf("missing" to missing, "available" to available), actual)
    }
}
