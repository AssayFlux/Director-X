package com.directorx.editor.nativeengine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoliMediaOrchestratorTest {
    @Test
    fun probeRequestTargetsRegisteredLensWorker() {
        val request = JSONObject(
            MoliMediaOrchestrator.buildProbeRequest(
                inputPath = "/data/user/0/com.directorx.editor/cache/moli-inputs/input.mp4",
                allowedRoot = "/data/user/0/com.directorx.editor/cache/moli-inputs"
            )
        )

        assertEquals(
            "Probe selected media using the Android MOLI LENS worker",
            request.getString("goal")
        )
        assertTrue(request.getJSONObject("inputs").length() == 0)

        val steps = request.getJSONArray("steps")
        assertEquals(1, steps.length())
        val step = steps.getJSONObject(0)
        assertEquals("probe-media", step.getString("id"))
        assertEquals("LENS", step.getString("tool"))
        assertEquals(
            "/data/user/0/com.directorx.editor/cache/moli-inputs/input.mp4",
            step.getJSONObject("inputs").getString("input_path")
        )
        assertEquals(
            "/data/user/0/com.directorx.editor/cache/moli-inputs",
            step.getJSONObject("inputs").getString("allowed_root")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun probeRequestRejectsBlankPaths() {
        MoliMediaOrchestrator.buildProbeRequest("", "/private/cache")
    }
}
