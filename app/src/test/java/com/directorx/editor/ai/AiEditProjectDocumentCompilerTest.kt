package com.directorx.editor.ai

import com.directorx.editor.engine.AutoSaveState
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.engine.ProjectMediaAsset
import com.directorx.editor.model.Project
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.TransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
class AiEditProjectDocumentCompilerTest {
    @Test fun compilesValidatedOperationsIntoCanonicalEditableDocument() {
        val request = AiEditRequest(
            sessionId = "session-1",
            projectId = "project-1",
            baseProjectRevision = "revision-1",
            prompt = "Make a short travel edit with captions",
            sourceAssets = listOf(
                AiEditSourceAsset("video-1", "fingerprint-v1", "content://media/video/1", AiEditAssetKind.VIDEO, 10_000),
                AiEditSourceAsset("video-2", "fingerprint-v2", "content://media/video/2", AiEditAssetKind.VIDEO, 10_000),
                AiEditSourceAsset("audio-1", "fingerprint-a1", "content://media/audio/1", AiEditAssetKind.AUDIO, 10_000),
            ),
            output = AiEditOutputSpec(5_000, 1080, 1920),
        )
        val plan = AiEditPlan(
            planId = "plan-1",
            sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            summary = "Two-shot travel edit",
            confidence = 0.9f,
            operations = listOf(
                AiEditOperation.PlaceClip("clip-1", "video-1", 0, 2_000, 0),
                AiEditOperation.PlaceClip("clip-2", "video-2", 2_000, 4_000, 2_000),
                AiEditOperation.AddTransition("transition-1", "clip-1", "clip-2", 400, "CROSS_DISSOLVE"),
                AiEditOperation.AddCaption("caption-1", "A new journey", 500, 1_500),
                AiEditOperation.SetAudioGain("gain-1", "audio-1", 0, 3_000, -6f),
            ),
        )
        val compiled = AiEditProjectDocumentCompiler.compile(
            Project(id = "project-1", name = "Travel"),
            request,
            plan,
            nowEpochMs = 1234L,
        )
        val state = compiled.document.state
        val video = state.tracks.single { it.type == TrackType.VIDEO }
        val audio = state.tracks.single { it.type == TrackType.AUDIO }
        assertEquals(2, video.clips.size)
        assertEquals(TransitionType.DISSOLVE, video.clips[0].tailTransition?.type)
        assertEquals(TransitionType.DISSOLVE, video.clips[1].headTransition?.type)
        assertEquals(1, audio.clips.size)
        assertEquals(0.501f, audio.clips.single().volume, 0.01f)
        assertEquals("A new journey", state.textOverlays.single().text)
        assertEquals(5_000L, compiled.document.project.durationMs)
        assertEquals(1080, compiled.document.project.canvasDimensions.width)
        assertEquals(1920, compiled.document.project.canvasDimensions.height)
        assertEquals(30, compiled.document.project.frameRate)
        assertEquals(com.directorx.editor.model.AspectRatio.CUSTOM, compiled.document.project.aspectRatio)
        assertEquals(2, compiled.document.project.version)
        assertEquals(2, compiled.document.documentVersion)
        assertNotNull(compiled.document)
    }

    @Test fun compilesClipSpeedReverseAndAllowlistedEffects() {
        val request = AiEditRequest(
            sessionId = "session-1", projectId = "project-1", baseProjectRevision = "revision-1",
            prompt = "Speed up the opening and brighten it",
            sourceAssets = listOf(AiEditSourceAsset("video-1", "f1", "content://media/video/1", AiEditAssetKind.VIDEO, 10_000L)),
            output = AiEditOutputSpec(5_000L, 1920, 1080),
        )
        val plan = AiEditPlan(
            planId = "plan-1", sessionId = request.sessionId, baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            summary = "Two-times speed and brightness", confidence = 0.9f,
            operations = listOf(
                AiEditOperation.PlaceClip("clip-1", "video-1", 0L, 4_000L, 0L),
                AiEditOperation.SetClipSpeed("speed-1", "clip-1", 2f, reversed = true),
                AiEditOperation.SetClipTransform("transform-1", "clip-1", rotationDegrees = 12f,
                    scaleX = 1.2f, scaleY = 1.1f, positionX = 0.2f, positionY = -0.1f, opacity = 0.8f,
                    flipHorizontal = true, flipVertical = false),
                AiEditOperation.AddClipEffect("effect-1", "clip-1", "BRIGHTNESS", mapOf("value" to 0.5f)),
            ),
        )
        val compiled = AiEditProjectDocumentCompiler.compile(Project(id = request.projectId), request, plan)
        val clip = compiled.document.state.tracks.single().clips.single()
        assertEquals(2f, clip.speed, 0f)
        org.junit.Assert.assertTrue(clip.isReversed)
        assertEquals(2_000L, clip.durationMs)
        assertEquals(12f, clip.rotation, 0f)
        assertEquals(1.2f, clip.scaleX, 0f)
        assertEquals(1.1f, clip.scaleY, 0f)
        assertEquals(0.2f, clip.positionX, 0f)
        assertEquals(-0.1f, clip.positionY, 0f)
        assertEquals(0.8f, clip.opacity, 0f)
        org.junit.Assert.assertTrue(clip.flipHorizontal)
        assertEquals(1, clip.effects.size)
        assertEquals("effect-1", clip.effects.single().id)
        assertEquals(EffectType.BRIGHTNESS, clip.effects.single().type)
        assertEquals(0.5f, clip.effects.single().params.getValue("value"), 0f)
    }

    @Test fun rejectsSpeedChangeThatCreatesAnOverlap() {
        val request = AiEditRequest(
            sessionId = "session-1", projectId = "project-1", baseProjectRevision = "revision-1",
            prompt = "Slow the first shot",
            sourceAssets = listOf(
                AiEditSourceAsset("video-1", "f1", "content://media/video/1", AiEditAssetKind.VIDEO, 10_000L),
                AiEditSourceAsset("video-2", "f2", "content://media/video/2", AiEditAssetKind.VIDEO, 10_000L),
            ),
            output = AiEditOutputSpec(10_000L, 1920, 1080),
        )
        val plan = AiEditPlan(
            planId = "plan-1", sessionId = request.sessionId, baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            summary = "Slow first shot", confidence = 0.8f,
            operations = listOf(
                AiEditOperation.PlaceClip("clip-1", "video-1", 0L, 4_000L, 0L),
                AiEditOperation.PlaceClip("clip-2", "video-2", 0L, 2_000L, 4_000L),
                AiEditOperation.SetClipSpeed("speed-1", "clip-1", 0.5f),
            ),
        )
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AiEditProjectDocumentCompiler.compile(Project(id = request.projectId), request, plan)
        }
    }

    @Test fun preservesMediaBinMetadataWhenReplacingTheTimeline() {
        val project = Project(id = "project-1", name = "Travel")
        val mediaAsset = ProjectMediaAsset(
            assetId = "media-bin-asset",
            managedUri = "file:///data/user/0/com.directorx.editor/files/media/source.mp4",
            originalUri = "content://media/video/1",
            displayName = "source.mp4",
            mediaType = "video",
            mimeType = "video/mp4",
            sizeBytes = 4_096L,
            durationMs = 10_000L,
            width = 1920,
            height = 1080,
            quickFingerprint = "sha256:quick-fingerprint",
            importStatus = "ready",
            lastVerifiedAtEpochMs = 1_234L,
        )
        val baseDocument = ProjectDocumentApplicator.capture(
            project,
            AutoSaveState(projectId = project.id, mediaAssets = listOf(mediaAsset)),
        )
        val request = AiEditRequest(
            sessionId = "session-1",
            projectId = project.id,
            baseProjectRevision = "revision-1",
            prompt = "Create a short highlight",
            sourceAssets = listOf(
                AiEditSourceAsset("video-1", "fingerprint-v1", "content://media/video/1", AiEditAssetKind.VIDEO, 10_000L),
            ),
            output = AiEditOutputSpec(5_000L, 1920, 1080),
        )
        val plan = AiEditPlan(
            planId = "plan-1",
            sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            summary = "A concise travel highlight",
            confidence = 0.9f,
            operations = listOf(AiEditOperation.PlaceClip("clip-1", "video-1", 0L, 4_000L, 0L)),
        )

        val compiled = AiEditProjectDocumentCompiler.compile(
            project = project,
            request = request,
            plan = plan,
            baseDocument = baseDocument,
        )

        assertEquals(listOf(mediaAsset), compiled.document.state.mediaAssets)
        assertEquals("A concise travel highlight", compiled.summary)
        assertEquals(1, compiled.document.state.tracks.single { it.type == TrackType.VIDEO }.clips.size)
    }

    @Test fun rejectsOverlappingClipsOnTheSameTrack() {
        val request = AiEditRequest(
            sessionId = "session-1", projectId = "project-1", baseProjectRevision = "revision-1",
            prompt = "Make a short edit",
            sourceAssets = listOf(
                AiEditSourceAsset("video-1", "f1", "content://media/video/1", AiEditAssetKind.VIDEO, 10_000),
                AiEditSourceAsset("video-2", "f2", "content://media/video/2", AiEditAssetKind.VIDEO, 10_000),
            ),
            output = AiEditOutputSpec(5_000, 1920, 1080),
        )
        val plan = AiEditPlan(
            planId = "plan-1", sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            summary = "Overlapping shots", confidence = 0.5f,
            operations = listOf(
                AiEditOperation.PlaceClip("clip-1", "video-1", 0, 2_000, 0),
                AiEditOperation.PlaceClip("clip-2", "video-2", 0, 2_000, 1_000),
            ),
        )
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AiEditProjectDocumentCompiler.compile(Project(id = "project-1"), request, plan)
        }
    }
}
