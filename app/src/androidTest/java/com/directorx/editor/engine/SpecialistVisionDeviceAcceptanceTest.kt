package com.directorx.editor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.RequiresDevice
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** On-device acceptance for the consent-gated EfficientDet and Pose MediaPipe tasks. */
@RunWith(AndroidJUnit4::class)
@RequiresDevice
class SpecialistVisionDeviceAcceptanceTest {
    @Test
    fun efficientDetAndPoseRunOnlyWithConsentAndReleaseOnTrim() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        installAsset(context.filesDir, "EfficientDetLite0/efficientdet_lite0_int8.tflite", "models/vision/efficientdet-lite0.tflite")
        installAsset(context.filesDir, "PoseLandmarkerLite/pose_landmarker_lite.task", "models/vision/pose-landmarker-lite.task")

        val gate = MediaPipeUsageGate(
            consentVersionFlow = flowOf(MediaPipeUsageGate.CONSENT_VERSION),
            persistConsentVersion = {},
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        val trimRegistry = MemoryTrimRegistry()
        val engine = SpecialistVisionEngine(context, gate, trimRegistry)
        assertTrue("MediaPipe consent was not applied", gate.isConsented())
        assertTrue("Pinned specialist vision models are not ready", engine.isAvailable())

        val clip = File(context.cacheDir, "specialist-vision-${System.nanoTime()}.mp4")
        val still = File(context.cacheDir, "specialist-vision-${System.nanoTime()}.png")
        instrumentation.context.assets.open("export-30s-av.mp4").use { input ->
            clip.outputStream().use(input::copyTo)
        }
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.DKGRAY)
            canvas.drawRect(120f, 40f, 520f, 340f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLUE })
            still.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        try {
            val uri = Uri.fromFile(clip)
            val objects = engine.detectObjects(uri)
            val poses = engine.estimatePose(uri)
            assertTrue("EfficientDet did not sample any frames", objects.isNotEmpty())
            assertTrue("Pose Landmarker did not sample any frames", poses.isNotEmpty())
            assertTrue(objects.flatMap { it.detections }.all { detection ->
                detection.score.isFinite() && detection.left in 0f..1f && detection.right in 0f..1f &&
                    detection.top in 0f..1f && detection.bottom in 0f..1f
            })
            assertTrue(poses.flatMap { it.poses }.flatten().all { point ->
                point.x.isFinite() && point.y.isFinite() && point.z.isFinite()
            })
            val stillUri = Uri.fromFile(still)
            val stillObjects = engine.detectObjects(stillUri)
            val stillPoses = engine.estimatePose(stillUri)
            assertEquals(1, stillObjects.size)
            assertEquals(1, stillPoses.size)
            assertEquals(0L, stillObjects.single().timestampMs)

            val trim = trimRegistry.dispatch(listOf(MemoryTrimAction.UNLOAD_LARGE_MODELS))
            assertTrue("MADAM did not release specialist vision tasks", trim.isNotEmpty() && trim.all { it.succeeded })
            gate.revokeConsent()
            assertFalse("Revoked MediaPipe consent must block task recreation", gate.isConsented())
            assertFalse("Object detection capability must disappear after consent revocation", engine.isObjectAvailable())
            assertFalse("Pose capability must disappear after consent revocation", engine.isPoseAvailable())
        } finally {
            clip.delete()
            still.delete()
        }
    }

    private fun installAsset(root: File, assetPath: String, targetPath: String) {
        val target = File(root, targetPath)
        check(target.parentFile?.isDirectory == true || target.parentFile?.mkdirs() == true)
        InstrumentationRegistry.getInstrumentation().targetContext.assets.open(assetPath).use { input ->
            target.outputStream().use(input::copyTo)
        }
    }
}
