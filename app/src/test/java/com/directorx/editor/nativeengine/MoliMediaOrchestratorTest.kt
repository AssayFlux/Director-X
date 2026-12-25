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

    @Test
    fun scribeRequestTargetsRegisteredWorkerWithBoundedOutput() {
        val segments = org.json.JSONArray()
            .put(JSONObject().put("start_seconds", 0.0).put("end_seconds", 1.25).put("text", "Hello MOLI"))
        val request = JSONObject(MoliMediaOrchestrator.buildScribeRequest(
            segments = segments,
            outputPath = "/data/user/0/com.directorx.editor/cache/moli-outputs/captions.srt",
            allowedRoot = "/data/user/0/com.directorx.editor/cache/moli-outputs"
        ))
        assertEquals("SCRIBE", request.getJSONArray("steps").getJSONObject(0).getString("tool"))
        val inputs = request.getJSONArray("steps").getJSONObject(0).getJSONObject("inputs")
        assertEquals(1, inputs.getJSONArray("segments").length())
        assertEquals(
            "/data/user/0/com.directorx.editor/cache/moli-outputs",
            inputs.getString("allowed_root")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun scribeRequestRejectsEmptySegments() {
        MoliMediaOrchestrator.buildScribeRequest(
            org.json.JSONArray(), "/private/output.srt", "/private"
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun probeRequestRejectsBlankPaths() {
        MoliMediaOrchestrator.buildProbeRequest("", "/private/cache")
    }
}
