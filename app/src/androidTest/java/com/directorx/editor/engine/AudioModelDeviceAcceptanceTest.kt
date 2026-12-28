package com.directorx.editor.engine

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.RequiresDevice
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runtime acceptance for the pinned Silero ONNX and YAMNet TFLite audio models. */
@RunWith(AndroidJUnit4::class)
@RequiresDevice
class AudioModelDeviceAcceptanceTest {
    @Test
    fun sileroAndYamnetRunOnTheBundledRuntimeAndReleaseUnderMadamPressure() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        installAsset(context.filesDir, "SileroVAD/model.onnx", "models/audio/silero-vad/model.onnx")
        installAsset(context.filesDir, "YAMNet/lite-model_yamnet_tflite_1.tflite", "models/audio/yamnet/model.tflite")
        installAsset(context.filesDir, "YAMNet/yamnet_class_map.csv", "models/audio/yamnet/yamnet_class_map.csv")

        val trimRegistry = MemoryTrimRegistry()
        val audioEngine = AudioEngine(context, trimRegistry)
        val silero = SileroVadEngine(context, audioEngine, trimRegistry)
        val yamnet = YamnetEngine(context, audioEngine, trimRegistry)
        assertTrue("Silero VAD model did not pass its pinned SHA-256", silero.isModelReady())
        assertTrue("YAMNet model or 521-class map did not pass validation", yamnet.isModelReady())

        val clip = File(context.cacheDir, "audio-model-acceptance-${System.nanoTime()}.mp4")
        instrumentation.context.assets.open("export-30s-av.mp4").use { input ->
            clip.outputStream().use(input::copyTo)
        }
        try {
            val uri = Uri.fromFile(clip)
            val speech = silero.detectSpeech(uri)
            assertTrue("Silero VAD returned invalid intervals", speech.all { it.startMs >= 0L && it.endMs > it.startMs })

            val events = yamnet.classify(uri)
            assertTrue("YAMNet returned no audio windows", events.isNotEmpty())
            assertTrue("YAMNet returned malformed class scores", events.all { window ->
                window.classes.size == 5 && window.classes.all { it.label.isNotBlank() && it.score.isFinite() }
            })

            val trim = trimRegistry.dispatch(listOf(MemoryTrimAction.UNLOAD_LARGE_MODELS))
            assertEquals(2, trim.size)
            assertTrue("MADAM failed to release an idle audio model", trim.all { it.succeeded })
        } finally {
            clip.delete()
        }
    }

    private fun installAsset(root: File, assetPath: String, targetPath: String) {
        val target = File(root, targetPath)
        check(target.parentFile?.isDirectory == true || target.parentFile?.mkdirs() == true)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.targetContext.assets.open(assetPath).use { input ->
            target.outputStream().use(input::copyTo)
        }
    }
}
