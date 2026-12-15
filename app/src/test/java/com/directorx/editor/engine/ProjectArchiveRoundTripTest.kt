package com.directorx.editor.engine

import android.content.Context
import android.net.Uri
import com.directorx.editor.model.Caption
import com.directorx.editor.model.CaptionStyle
import com.directorx.editor.model.CaptionWord
import com.directorx.editor.model.ColorCurves
import com.directorx.editor.model.CurvePoint
import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectKeyframe
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Easing
import com.directorx.editor.model.Keyframe
import com.directorx.editor.model.KeyframeProperty
import com.directorx.editor.model.Mask
import com.directorx.editor.model.MaskPoint
import com.directorx.editor.model.MaskType
import com.directorx.editor.model.SpeedCurve
import com.directorx.editor.model.SpeedPoint
import com.directorx.editor.model.Transition
import com.directorx.editor.model.TransitionEasing
import com.directorx.editor.model.TransitionType
import com.directorx.editor.model.Clip
import com.directorx.editor.model.ColorGrade
import com.directorx.editor.model.Project
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.Watermark
import com.directorx.editor.model.WatermarkPosition
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowStatFs
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class ProjectArchiveRoundTripTest {

    @get:Rule
    val temp = TemporaryFolder()

    @After
    fun resetStorageStats() {
        ShadowStatFs.reset()
    }

    @Test
    fun previewReadsBoundedMetadataWithoutExtractingPayloads() = runBlocking {
        val context = RuntimeEnvironment.getApplication().applicationContext as Context
        val media = temp.newFile("preview-source.mp4").apply { writeBytes("preview-media".toByteArray()) }
        val state = AutoSaveState(
            projectId = "preview-project",
            tracks = listOf(
                Track(
                    type = TrackType.VIDEO,
                    index = 0,
                    clips = listOf(
                        Clip(
                            sourceUri = Uri.fromFile(media),
                            sourceDurationMs = 1_000L,
                            timelineStartMs = 0L
                        )
                    )
                )
            )
        )
        val archive = File(temp.root, "preview.directorx")
        assertTrue(ProjectArchive.exportArchive(context, state, archive))
        val stagingDir = File(context.cacheDir, "directorx-project-archive-staging")
        val filesBefore = stagingDir.listFiles().orEmpty().map { it.name }.sorted()

        val preview = ProjectArchive.previewArchive(context, Uri.fromFile(archive))

        assertTrue(preview.valid)
        assertEquals(1, preview.packagedMedia)
        assertEquals(1, preview.report.mediaTotal)
        assertEquals(filesBefore, stagingDir.listFiles().orEmpty().map { it.name }.sorted())
        assertFalse(File(temp.root, "preview-import").exists())
    }

    @Test
    fun canonicalProjectMetadataSurvivesArchiveRoundTrip() = runBlocking {
        val context = RuntimeEnvironment.getApplication().applicationContext as Context
        val document = ProjectDocumentApplicator.capture(
            project = Project(
                id = "archive-project",
                name = "Archive title",
                notes = "Keep metadata",
                createdAt = 11L,
                updatedAt = 12L,
            ),
            state = AutoSaveState(projectId = "archive-project", playheadMs = 600L),
        )
        val archive = File(temp.root, "canonical.clearcut")
        assertTrue(ProjectArchive.exportArchive(context, document, archive))
        registerStorageCapacity(context, temp.root)

        val result = ProjectArchive.importArchiveWithReport(
            context = context,
            archiveUri = Uri.fromFile(archive),
            targetDir = File(temp.root, "canonical-import"),
        )

        assertTrue(result.errorMessage, result.errorMessage == null)
        val restored = requireNotNull(result.document)
        assertEquals("archive-project", restored.project.id)
        assertEquals("Archive title", restored.project.name)
        assertEquals("Keep metadata", restored.project.notes)
        assertEquals(600L, restored.state.playheadMs)
    }

    @Test
    fun professionalTimelineEditsSurviveProjectArchiveRoundTrip() = runBlocking {
        val context = RuntimeEnvironment.getApplication().applicationContext as Context
        val media = temp.newFile("professional-source.mp4").apply {
            writeBytes("professional-media".toByteArray())
        }
        val nested = Clip(
            id = "nested-clip",
            sourceUri = Uri.fromFile(media),
            sourceDurationMs = 20_000L,
            timelineStartMs = 0L,
            trimStartMs = 500L,
            trimEndMs = 18_000L,
            effects = listOf(
                Effect(
                    type = EffectType.CONTRAST,
                    params = mapOf("value" to 1.35f),
                    enabled = true,
                    keyframes = listOf(
                        EffectKeyframe(
                            timeOffsetMs = 750L,
                            paramName = "value",
                            value = 1.5f,
                            easing = Easing.EASE_IN_OUT,
                        )
                    ),
                )
            ),
            captions = listOf(
                Caption(
                    text = "Nested caption",
                    startTimeMs = 250L,
                    endTimeMs = 1_500L,
                    words = listOf(CaptionWord("Nested", 250L, 700L, 0.97f)),
                )
            ),
        )
        val originalClip = Clip(
            id = "professional-clip",
            assetId = "asset-professional",
            sourceUri = Uri.fromFile(media),
            sourceDurationMs = 20_000L,
            timelineStartMs = 1_200L,
            audioSyncOffsetMs = -40L,
            trimStartMs = 1_000L,
            trimEndMs = 19_000L,
            effects = listOf(
                Effect(
                    type = EffectType.BRIGHTNESS,
                    params = mapOf("value" to 0.25f),
                    keyframes = listOf(
                        EffectKeyframe(1_000L, "value", 0.4f, Easing.EASE_OUT)
                    ),
                )
            ),
            headTransition = Transition(
                type = TransitionType.DISSOLVE,
                durationMs = 320L,
                easing = TransitionEasing.EASE_IN_OUT,
            ),
            tailTransition = Transition(
                type = TransitionType.FADE_BLACK,
                durationMs = 480L,
                easing = TransitionEasing.EASE_OUT,
            ),
            volume = 0.72f,
            speed = 1.25f,
            isReversed = false,
            opacity = 0.88f,
            rotation = 3.5f,
            scaleX = 1.1f,
            scaleY = 0.95f,
            flipHorizontal = true,
            positionX = 0.12f,
            positionY = -0.08f,
            fadeInMs = 220L,
            fadeOutMs = 330L,
            keyframes = listOf(
                Keyframe(
                    timeOffsetMs = 900L,
                    property = KeyframeProperty.OPACITY,
                    value = 0.65f,
                    easing = Easing.EASE_IN,
                )
            ),
            speedCurve = SpeedCurve(
                points = listOf(SpeedPoint(0f, 0.75f), SpeedPoint(1f, 1.5f))
            ),
            colorGrade = ColorGrade(
                gammaR = 1.12f,
                gainB = 1.18f,
                curves = ColorCurves(
                    master = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.62f), CurvePoint(1f, 1f))
                ),
            ),
            masks = listOf(
                Mask(
                    type = MaskType.RECTANGLE,
                    points = listOf(MaskPoint(0.1f, 0.2f), MaskPoint(0.8f, 0.9f)),
                    feather = 0.12f,
                    opacity = 0.7f,
                    inverted = true,
                )
            ),
            isCompound = true,
            compoundClips = listOf(nested),
            captions = listOf(
                Caption(
                    text = "Professional round trip",
                    startTimeMs = 1_400L,
                    endTimeMs = 3_200L,
                    words = listOf(
                        CaptionWord("Professional", 1_400L, 2_100L, 0.99f),
                        CaptionWord("round", 2_100L, 2_500L, 0.98f),
                        CaptionWord("trip", 2_500L, 3_200L, 0.98f),
                    ),
                    style = CaptionStyle(fontSize = 42f, outline = true, shadow = true),
                )
            ),
            groupId = "group-professional",
            name = "Professional clip",
        )
        val track = Track(
            id = "professional-video-track",
            type = TrackType.VIDEO,
            index = 0,
            clips = listOf(originalClip),
            timelineOffsetMs = 80L,
            isLocked = true,
            isVisible = true,
            volume = 0.9f,
            pan = -0.2f,
            opacity = 0.93f,
        )
        val document = ProjectDocumentApplicator.capture(
            project = Project(
                id = "professional-round-trip",
                name = "Professional round trip",
                notes = "Keep every edit field",
                frameRate = 24,
                frameRateNumerator = 24_000,
                frameRateDenominator = 1_001,
                createdAt = 21L,
                updatedAt = 34L,
            ),
            state = AutoSaveState(
                projectId = "professional-round-trip",
                tracks = listOf(track),
                playheadMs = 2_500L,
            ),
        )
        val archive = File(temp.root, "professional.directorx")
        assertTrue(ProjectArchive.exportArchive(context, document, archive))
        registerStorageCapacity(context, temp.root)

        val imported = ProjectArchive.importArchiveWithReport(
            context = context,
            archiveUri = Uri.fromFile(archive),
            targetDir = File(temp.root, "professional-import"),
        )
        assertNull(imported.errorMessage)
        val restored = requireNotNull(imported.document)
        assertEquals(24_000, restored.project.frameRateNumerator)
        assertEquals(1_001, restored.project.frameRateDenominator)
        assertEquals("Keep every edit field", restored.project.notes)
        assertEquals(2_500L, restored.state.playheadMs)

        val restoredTrack = restored.state.tracks.single()
        assertEquals("professional-video-track", restoredTrack.id)
        assertEquals(80L, restoredTrack.timelineOffsetMs)
        assertTrue(restoredTrack.isLocked)
        assertEquals(0.9f, restoredTrack.volume)
        assertEquals(-0.2f, restoredTrack.pan)
        val restoredClip = restoredTrack.clips.single()
        assertEquals("professional-clip", restoredClip.id)
        assertEquals("asset-professional", restoredClip.assetId)
        assertEquals(-40L, restoredClip.audioSyncOffsetMs)
        assertEquals(1_000L, restoredClip.trimStartMs)
        assertEquals(19_000L, restoredClip.trimEndMs)
        assertEquals(1.25f, restoredClip.speed)
        assertEquals(0.72f, restoredClip.volume)
        assertEquals(0.88f, restoredClip.opacity)
        assertEquals(3.5f, restoredClip.rotation)
        assertTrue(restoredClip.flipHorizontal)
        assertEquals(220L, restoredClip.fadeInMs)
        assertEquals(330L, restoredClip.fadeOutMs)
        assertEquals(originalClip.effects, restoredClip.effects)
        assertEquals(originalClip.headTransition, restoredClip.headTransition)
        assertEquals(originalClip.tailTransition, restoredClip.tailTransition)
        assertEquals(originalClip.keyframes, restoredClip.keyframes)
        assertEquals(originalClip.speedCurve, restoredClip.speedCurve)
        assertEquals(originalClip.colorGrade, restoredClip.colorGrade)
        assertEquals(originalClip.masks, restoredClip.masks)
        assertEquals(originalClip.captions, restoredClip.captions)
        assertEquals("group-professional", restoredClip.groupId)
        assertTrue(restoredClip.isCompound)
        assertEquals(1, restoredClip.compoundClips.size)
        val restoredNested = restoredClip.compoundClips.single()
        assertEquals("nested-clip", restoredNested.id)
        assertEquals(originalClip.compoundClips.single().effects, restoredNested.effects)
        assertEquals(originalClip.compoundClips.single().captions, restoredNested.captions)
    }

    @Test
    fun rejectedCompressionBombLeavesNoDestinationOrImportStage() = runBlocking {
        val context = RuntimeEnvironment.getApplication().applicationContext as Context
        val archive = File(temp.root, "compression-bomb.clearcut")
        ZipOutputStream(FileOutputStream(archive)).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(AutoSaveState(projectId = "bomb").serialize().toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("media/repeated.bin"))
            repeat(1_024) { zip.write(ByteArray(1_024)) }
            zip.closeEntry()
        }
        val target = File(temp.root, "rejected-import")
        registerStorageCapacity(context, temp.root)

        val result = ProjectArchive.importArchiveWithReport(
            context = context,
            archiveUri = Uri.fromFile(archive),
            targetDir = target
        )

        assertNull(result.state)
        assertTrue(result.errorMessage, result.errorMessage.orEmpty().contains("compression-ratio"))
        assertFalse(target.exists())
        assertTrue(temp.root.listFiles().orEmpty().none { it.name.startsWith(".rejected-import.import-") })
        assertTrue(
            File(context.cacheDir, "directorx-project-archive-staging")
                .listFiles()
                .orEmpty()
                .none { it.name.startsWith("project-import-") }
        )
    }

    @Test
    fun customFontLutAndWatermarkSurviveAfterOriginalAssetsAreRemoved() = runBlocking {
        val context = RuntimeEnvironment.getApplication().applicationContext as Context
        val media = temp.newFile("source.mp4").apply { writeBytes("media".toByteArray()) }
        val lut = temp.newFile("look.cube").apply { writeText("LUT_3D_SIZE 2\n0 0 0\n1 1 1\n") }
        val watermark = temp.newFile("brand.png").apply { writeBytes("watermark-bytes".toByteArray()) }
        val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
        val font = File(fontsDir, "portable-font.ttf").apply { writeBytes("font-bytes".toByteArray()) }
        val fontFamily = FontRegistry.CUSTOM_PREFIX + font.name
        val state = AutoSaveState(
            projectId = "portable-project",
            tracks = listOf(
                Track(
                    type = TrackType.VIDEO,
                    index = 0,
                    clips = listOf(
                        Clip(
                            sourceUri = Uri.fromFile(media),
                            sourceDurationMs = 1_000L,
                            timelineStartMs = 0L,
                            colorGrade = ColorGrade(lutPath = lut.absolutePath),
                            captions = listOf(
                                Caption(
                                    text = "Portable",
                                    startTimeMs = 0L,
                                    endTimeMs = 900L,
                                    style = CaptionStyle(fontFamily = fontFamily)
                                )
                            )
                        )
                    )
                )
            ),
            exportWatermark = Watermark(
                sourceUri = Uri.fromFile(watermark),
                position = WatermarkPosition.TOP_LEFT,
                opacity = 0.65f,
                scalePercent = 19
            )
        )
        val archive = File(temp.root, "portable.clearcut")

        assertTrue(ProjectArchive.exportArchive(context, state, archive))
        assertTrue(media.delete())
        assertTrue(lut.delete())
        assertTrue(watermark.delete())
        assertTrue(font.delete())
        registerStorageCapacity(context, temp.root)

        val result = ProjectArchive.importArchiveWithReport(
            context = context,
            archiveUri = Uri.fromFile(archive),
            targetDir = File(temp.root, "clean-import")
        )

        assertNotNull(result.errorMessage, result.state)
        assertTrue(temp.root.listFiles().orEmpty().none { it.name.startsWith(".clean-import.import-") })
        val restored = requireNotNull(result.state)
        assertTrue(result.report.warnings.isEmpty())
        val restoredClip = restored.tracks.single().clips.single()
        val restoredLut = File(requireNotNull(restoredClip.colorGrade?.lutPath))
        assertNotEquals(lut.absolutePath, restoredLut.absolutePath)
        assertTrue(restoredLut.isFile)
        assertTrue(restoredLut.readText().startsWith("LUT_3D_SIZE 2"))

        val restoredFamily = restoredClip.captions.single().style.fontFamily
        assertNotEquals(fontFamily, restoredFamily)
        assertTrue(restoredFamily.startsWith(FontRegistry.CUSTOM_PREFIX))
        val restoredFont = File(fontsDir, restoredFamily.removePrefix(FontRegistry.CUSTOM_PREFIX))
        assertEquals("font-bytes", restoredFont.readText())

        val restoredWatermark = requireNotNull(restored.exportWatermark)
        assertNotEquals(Uri.fromFile(watermark).toString(), restoredWatermark.sourceUri.toString())
        assertEquals("watermark-bytes", File(requireNotNull(restoredWatermark.sourceUri.path)).readText())
        assertEquals(WatermarkPosition.TOP_LEFT, restoredWatermark.position)
        assertEquals(0.65f, restoredWatermark.opacity)
        assertEquals(19, restoredWatermark.scalePercent)
    }

    private fun registerStorageCapacity(context: Context, destinationParent: File) {
        val blockCount = 2_000_000
        val freeBlocks = 1_800_000
        ShadowStatFs.registerStats(destinationParent, blockCount, freeBlocks, freeBlocks)
        ShadowStatFs.registerStats(
            File(context.cacheDir, "directorx-project-archive-staging"),
            blockCount,
            freeBlocks,
            freeBlocks
        )
    }
}
