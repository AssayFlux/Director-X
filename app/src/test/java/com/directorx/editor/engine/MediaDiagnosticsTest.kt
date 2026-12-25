package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDiagnosticsTest {

    @Test
    fun nativeLensProbeMetadataIsParsedAndInvalidDurationIsIgnored() {
        val parsed = NativeMediaProbe.fromJson(
            org.json.JSONObject()
                .put("duration_ms", 12_500L)
                .put("width", 1920)
                .put("height", 1080)
                .put("has_video", true)
                .put("has_audio", true)
                .put("video_codec", "h264")
                .put("audio_codec", "aac")
                .put("stream_count", 2)
        )
        assertEquals(12_500L, parsed.durationMs)
        assertEquals(1920, parsed.width)
        assertEquals(1080, parsed.height)
        assertTrue(parsed.hasVideo)
        assertTrue(parsed.hasAudio)
        assertEquals("h264", parsed.videoCodec)
        assertEquals("aac", parsed.audioCodec)
        assertEquals(2, parsed.streamCount)

        val invalidDuration = NativeMediaProbe.fromJson(
            org.json.JSONObject().put("duration_ms", -1).put("width", -4)
        )
        assertNull(invalidDuration.durationMs)
        assertEquals(0, invalidDuration.width)
    }

    @Test
    fun timestampRiskFlagsUnreadableOrUnorderedVideoSamples() {
        assertEquals(
            "No readable samples were found.",
            timestampRiskFor(
                MediaTimestampStats(
                    sampleCount = 0,
                    hasNonMonotonicTimestamps = false,
                    hasSyncFrames = false,
                ),
                isVideo = true,
            )
        )
        assertEquals(
            "Sample timestamps are not monotonic.",
            timestampRiskFor(
                MediaTimestampStats(
                    sampleCount = 12,
                    hasNonMonotonicTimestamps = true,
                    hasSyncFrames = true,
                ),
                isVideo = true,
            )
        )
        assertEquals(
            "No video sync frames were reported.",
            timestampRiskFor(
                MediaTimestampStats(
                    sampleCount = 12,
                    hasNonMonotonicTimestamps = false,
                    hasSyncFrames = false,
                ),
                isVideo = true,
            )
        )
        assertNull(
            timestampRiskFor(
                MediaTimestampStats(
                    sampleCount = 12,
                    hasNonMonotonicTimestamps = false,
                    hasSyncFrames = false,
                ),
                isVideo = false,
            )
        )
    }

    @Test
    fun colorRiskOnlyFlagsIncompleteHdrMetadata() {
        assertEquals(
            "HDR was detected but the source does not report complete color metadata.",
            colorRiskFor(hasHdr = true, colorStandard = "BT.2020", colorTransfer = null)
        )
        assertNull(colorRiskFor(hasHdr = true, colorStandard = "BT.2020", colorTransfer = "ST 2084"))
        assertNull(colorRiskFor(hasHdr = false, colorStandard = null, colorTransfer = null))
    }

    @Test
    fun nearestSyncFrameHonorsDirectionAndDropsInvalidTimes() {
        val syncFrames = listOf(1_000L, -5L, 0L, 2_000L, 1_000L)

        assertEquals(
            1_000L,
            nearestSyncFrameMs(syncFrames, 1_500L, SyncFrameDirection.PREVIOUS)
        )
        assertEquals(
            2_000L,
            nearestSyncFrameMs(syncFrames, 1_500L, SyncFrameDirection.NEXT)
        )
        assertEquals(
            0L,
            nearestSyncFrameMs(syncFrames, 0L, SyncFrameDirection.PREVIOUS)
        )
        assertNull(nearestSyncFrameMs(syncFrames, 2_001L, SyncFrameDirection.NEXT))
        assertTrue(nearestSyncFrameMs(emptyList(), 0L, SyncFrameDirection.NEXT) == null)
    }
}
