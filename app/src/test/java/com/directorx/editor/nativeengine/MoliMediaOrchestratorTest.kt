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

    @Test
    fun forgeRequestTargetsWorkerWithExplicitStreamContract() {
        val request = JSONObject(MoliMediaOrchestrator.buildForgeRequest(
            inputPath = "/private/exports/final.mp4",
            allowedRoot = "/private/exports",
            requireVideo = true,
            requireAudio = true,
            minimumDurationMs = 1200L,
        ))
        val step = request.getJSONArray("steps").getJSONObject(0)
        assertEquals("FORGE", step.getString("tool"))
        assertEquals("validate-export", step.getString("id"))
        val inputs = step.getJSONObject("inputs")
        assertEquals("/private/exports/final.mp4", inputs.getString("input_path"))
        assertTrue(inputs.getBoolean("require_video"))
        assertTrue(inputs.getBoolean("require_audio"))
        assertEquals(1200L, inputs.getLong("minimum_duration_ms"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun forgeRequestRejectsDurationOutsideSupportedRange() {
        MoliMediaOrchestrator.buildForgeRequest(
            inputPath = "/private/exports/final.mp4",
            allowedRoot = "/private/exports",
            minimumDurationMs = 86_400_001L,
        )
    }

    @Test
    fun orbitRequestTargetsRegisteredWorkerWithVideoAndAudioInputs() {
        val videos = org.json.JSONArray().put(
            JSONObject()
                .put("input_path", "/private/orbit/video.mp4")
                .put("reference_url", "content://media/video/1")
                .put("start_seconds", 1.0)
                .put("duration_seconds", 5.0)
                .put("timeline_start_seconds", 3.0)
        )
        val audio = org.json.JSONArray().put(
            JSONObject()
                .put("input_path", "/private/orbit/audio.m4a")
                .put("reference_url", "content://media/audio/2")
                .put("start_seconds", 0.5)
                .put("duration_seconds", 3.0)
                .put("timeline_start_seconds", 2.0)
        )
        val request = JSONObject(MoliMediaOrchestrator.buildOrbitRequest(
            name = "Project timeline",
            frameRate = 29.97,
            allowedRoot = "/private/orbit",
            clips = videos,
            audioTracks = audio,
        ))
        val step = request.getJSONArray("steps").getJSONObject(0)
        assertEquals("ORBIT", step.getString("tool"))
        assertEquals("build-timeline", step.getString("id"))
        val inputs = step.getJSONObject("inputs")
        assertEquals("Project timeline", inputs.getString("name"))
        assertEquals(29.97, inputs.getDouble("frame_rate"), 0.0)
        assertEquals(1, inputs.getJSONArray("clips").length())
        assertEquals(3.0, inputs.getJSONArray("clips").getJSONObject(0).getDouble("timeline_start_seconds"), 0.0)
        assertEquals(1, inputs.getJSONArray("audio_tracks").length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun orbitRequestRejectsInvalidFrameRate() {
        MoliMediaOrchestrator.buildOrbitRequest(
            name = "Invalid",
            frameRate = Double.NaN,
            allowedRoot = "/private/orbit",
            clips = org.json.JSONArray().put(JSONObject()),
        )
    }

    @Test
    fun waveGainRequestTargetsRegisteredWorkerWithBoundedGain() {
        val request = JSONObject(MoliMediaOrchestrator.buildWaveGainRequest(
            inputPath = "/data/user/0/com.directorx.editor/cache/moli-wave/input.wav",
            outputPath = "/data/user/0/com.directorx.editor/cache/moli-wave/output.wav",
            allowedRoot = "/data/user/0/com.directorx.editor/cache/moli-wave",
            gainDb = 3.0
        ))
        val step = request.getJSONArray("steps").getJSONObject(0)
        assertEquals("WAVE", step.getString("tool"))
        assertEquals("apply-gain", step.getString("id"))
        val inputs = step.getJSONObject("inputs")
        assertEquals(3.0, inputs.getDouble("gain_db"), 0.0)
        assertEquals(
            "/data/user/0/com.directorx.editor/cache/moli-wave",
            inputs.getString("allowed_root")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun waveGainRequestRejectsOutOfRangeGain() {
        MoliMediaOrchestrator.buildWaveGainRequest(
            "/private/input.wav", "/private/output.wav", "/private", 13.0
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

    @Test(expected = IllegalArgumentException::class)
    fun waveGainRequestRejectsNaNGain() {
        MoliMediaOrchestrator.buildWaveGainRequest(
            "/private/input.wav", "/private/output.wav", "/private", Double.NaN
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun waveGainRequestRejectsInfiniteGain() {
        MoliMediaOrchestrator.buildWaveGainRequest(
            "/private/input.wav", "/private/output.wav", "/private", Double.POSITIVE_INFINITY
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun waveGainRequestRejectsBlankOutputPath() {
        MoliMediaOrchestrator.buildWaveGainRequest(
            "/private/input.wav", "", "/private", 0.0
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun scribeRequestRejectsBlankOutputPath() {
        MoliMediaOrchestrator.buildScribeRequest(
            org.json.JSONArray().put(
                JSONObject().put("start_seconds", 0.0).put("end_seconds", 1.0).put("text", "caption")
            ),
            "",
            "/private"
        )
    }

    @Test
    fun scribeSegmentsAreSortedFilteredAndNormalized() {
        val segments = MoliMediaOrchestrator.buildScribeSegments(
            listOf(
                com.directorx.editor.model.Caption(
                    text = "later --> caption",
                    startTimeMs = 2_000L,
                    endTimeMs = 3_000L
                ),
                com.directorx.editor.model.Caption(
                    text = "   ",
                    startTimeMs = 0L,
                    endTimeMs = 500L
                ),
                com.directorx.editor.model.Caption(
                    text = "first",
                    startTimeMs = 500L,
                    endTimeMs = 1_000L
                ),
                com.directorx.editor.model.Caption(
                    text = "invalid duration",
                    startTimeMs = 1_000L,
                    endTimeMs = 1_000L
                )
            )
        )

        assertEquals(2, segments.length())
        assertEquals("first", segments.getJSONObject(0).getString("text"))
        assertEquals(0.5, segments.getJSONObject(0).getDouble("start_seconds"), 0.0)
        assertEquals("later -> caption", segments.getJSONObject(1).getString("text"))
        assertEquals(2.0, segments.getJSONObject(1).getDouble("start_seconds"), 0.0)
    }
    @Test
    fun waveOutputValidationChecksRiffBoundsAndPcmFormat() {
        fun pcm16Wave(riffSizeOverride: Long? = null, appendTrailingByte: Boolean = false): ByteArray {
            val bytes = java.io.ByteArrayOutputStream()
            val out = java.io.DataOutputStream(bytes)
            fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
            fun u16(value: Int) {
                out.writeByte(value and 0xff)
                out.writeByte((value ushr 8) and 0xff)
            }
            fun u32(value: Long) {
                repeat(4) { shift -> out.writeByte(((value ushr (shift * 8)) and 0xff).toInt()) }
            }
            ascii("RIFF")
            u32(riffSizeOverride ?: 40L)
            ascii("WAVE")
            ascii("fmt ")
            u32(16)
            u16(1) // PCM
            u16(2) // stereo
            u32(48_000)
            u32(192_000)
            u16(4)
            u16(16)
            ascii("data")
            u32(4)
            u16(0)
            u16(0)
            out.flush()
            if (appendTrailingByte) bytes.write(0x7f)
            return bytes.toByteArray()
        }

        val valid = java.io.File.createTempFile("moli-wave-valid", ".wav")
        val invalid = java.io.File.createTempFile("moli-wave-invalid", ".wav")
        val trailing = java.io.File.createTempFile("moli-wave-trailing", ".wav")
        try {
            valid.writeBytes(pcm16Wave())
            invalid.writeBytes(pcm16Wave(riffSizeOverride = 39L))
            trailing.writeBytes(pcm16Wave(appendTrailingByte = true))
            assertTrue(MoliMediaOrchestrator.isValidPcm16Wave(valid))
            assertTrue(!MoliMediaOrchestrator.isValidPcm16Wave(invalid))
            assertTrue(!MoliMediaOrchestrator.isValidPcm16Wave(trailing))
        } finally {
            valid.delete()
            invalid.delete()
            trailing.delete()
        }
    }

}
