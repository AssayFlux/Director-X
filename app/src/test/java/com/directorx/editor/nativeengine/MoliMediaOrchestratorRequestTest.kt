package com.directorx.editor.nativeengine

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MoliMediaOrchestratorRequestTest {
    @Test
    fun scribeBuildsWebVttRequestWithMatchingExtension() {
        val segments = JSONArray().put(
            JSONObject()
                .put("start_ms", 1250)
                .put("end_ms", 2450)
                .put("text", "Hello world")
        )
        val request = JSONObject(
            MoliMediaOrchestrator.buildScribeRequest(
                segments = segments,
                outputPath = "/cache/captions.vtt",
                allowedRoot = "/cache",
                format = "VTT",
            )
        )
        val step = request.getJSONArray("steps").getJSONObject(0)
        val inputs = step.getJSONObject("inputs")
        assertEquals("SCRIBE", step.getString("tool"))
        assertEquals("VTT", inputs.getString("format"))
        assertEquals("/cache/captions.vtt", inputs.getString("output_path"))
        assertEquals(1250, inputs.getJSONArray("segments").getJSONObject(0).getInt("start_ms"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun scribeRejectsMismatchedSubtitleExtension() {
        MoliMediaOrchestrator.buildScribeRequest(
            segments = JSONArray().put(
                JSONObject().put("start_seconds", 0.0).put("end_seconds", 1.0).put("text", "caption")
            ),
            outputPath = "/cache/captions.srt",
            allowedRoot = "/cache",
            format = "VTT",
        )
    }

    @Test
    fun waveBuildsSageMultitrackMixInputs() {
        val inputs = MoliMediaOrchestrator.buildWaveMixWorkerInputs(
            tracks = listOf(
                MoliWaveTrack(Uri.parse("content://media/audio/1"), gainDb = -3.0, offsetMs = 250L),
                MoliWaveTrack(Uri.parse("file:///cache/voice.wav"), gainDb = 1.5, offsetMs = 0L),
            ),
            targetPeakDbfs = -1.0,
        )
        val wave = inputs.getJSONObject("WAVE")
        val tracks = wave.getJSONArray("tracks")
        assertEquals("MIX", wave.getString("operation"))
        assertEquals(-1.0, wave.getDouble("target_peak_dbfs"), 1e-6)
        assertEquals(2, tracks.length())
        assertEquals(-3.0, tracks.getJSONObject(0).getDouble("gain_db"), 1e-6)
        assertEquals(250L, tracks.getJSONObject(0).getLong("offset_ms"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun waveRejectsMixTrackOutsideGainBounds() {
        MoliMediaOrchestrator.buildWaveMixWorkerInputs(
            tracks = listOf(MoliWaveTrack(Uri.parse("content://media/audio/1"), gainDb = 24.0)),
            targetPeakDbfs = -1.0,
        )
    }

    @Test
    fun waveBuildsPeakNormalizationRequest() {
        val request = JSONObject(
            MoliMediaOrchestrator.buildWaveNormalizeRequest(
                inputPath = "/cache/input.wav",
                outputPath = "/cache/output.wav",
                allowedRoot = "/cache",
                targetPeakDbfs = -1.0,
            )
        )
        val step = request.getJSONArray("steps").getJSONObject(0)
        val inputs = step.getJSONObject("inputs")
        assertEquals("WAVE", step.getString("tool"))
        assertEquals("NORMALIZE_PEAK", inputs.getString("operation"))
        assertEquals(-1.0, inputs.getDouble("target_peak_dbfs"), 1e-6)
    }
}
