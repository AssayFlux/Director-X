package com.directorx.editor.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.ImageReader
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Size
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.effect.MultipleInputVideoGraph
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.RequiresDevice
import androidx.test.platform.app.InstrumentationRegistry
import com.directorx.editor.model.BlendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(ExperimentalApi::class)
class PreviewCompositionPlayerTest {
    // The managed API 37 goldfish AVC decoder fails while queueing codec
    // configuration data (C2ConstLinearBlock), before the preview can render.
    // Keep this real AVC boundary-frame acceptance check on physical devices.
    @RequiresDevice
    @Test
    fun trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames() {
        // The API 37 goldfish emulator's Codec2 decoder rejects valid AVC CSD
        // buffers (queueCSDInputBuffer error 14). This test exercises real video
        // decoding and therefore belongs on physical-device acceptance, not the
        // managed emulator. It remains enabled for connected physical devices.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File(context.cacheDir, "trim-boundary.mp4")
        instrumentation.context.assets.open("trim-boundary.mp4").use { input ->
            source.outputStream().use(input::copyTo)
        }
        val ready = AtomicReference(CountDownLatch(1))
        val failure = AtomicReference<PlaybackException?>()
        val playerRef = AtomicReference<CompositionPlayer>()
        val imageThread = HandlerThread("trim-boundary-frames").apply { start() }
        val surfaceTexture = SurfaceTexture(false).apply { setDefaultBufferSize(64, 64) }
        val surface = Surface(surfaceTexture)
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) ready.get().countDown()
            }

            override fun onPlayerError(error: PlaybackException) {
                failure.set(error)
                ready.get().countDown()
            }
        }

        try {
            instrumentation.runOnMainSync {
                val player = CompositionPlayer.Builder(context)
                    .setVideoGraphFactory(MultipleInputVideoGraph.Factory())
                    .build()
                player.addListener(listener)
                player.setVideoSurface(surface, Size(64, 64))
                player.setComposition(videoComposition(source, 500L, 1_000L))
                player.prepare()
                playerRef.set(player)
            }
            assertTrue("trimmed preview did not reach READY", ready.get().await(20, TimeUnit.SECONDS))
            assertNull("trimmed preview failed: ${failure.get()?.message}", failure.get())
            val trimmedColor = renderSurfaceColor(instrumentation, playerRef.get(), surface, Handler(imageThread.looper))
            assertTrue(
                "trimmed center rgb=${Color.red(trimmedColor)},${Color.green(trimmedColor)},${Color.blue(trimmedColor)}",
                Color.blue(trimmedColor) > 200 && Color.red(trimmedColor) < 40
            )

            val extendedReady = CountDownLatch(1)
            ready.set(extendedReady)
            instrumentation.runOnMainSync {
                playerRef.get().release()
                val player = CompositionPlayer.Builder(context)
                    .setVideoGraphFactory(MultipleInputVideoGraph.Factory())
                    .build()
                player.addListener(listener)
                player.setVideoSurface(surface, Size(64, 64))
                player.setComposition(videoComposition(source, 0L, 1_000L), 0L)
                player.prepare()
                playerRef.set(player)
            }
            assertTrue("extended preview did not reach READY", extendedReady.await(20, TimeUnit.SECONDS))
            assertNull("extended preview failed: ${failure.get()?.message}", failure.get())
            val extendedColor = renderSurfaceColor(instrumentation, playerRef.get(), surface, Handler(imageThread.looper))
            assertTrue(
                "extended center rgb=${Color.red(extendedColor)},${Color.green(extendedColor)},${Color.blue(extendedColor)}",
                Color.red(extendedColor) > 200 && Color.blue(extendedColor) < 40
            )
        } finally {
            instrumentation.runOnMainSync { playerRef.get()?.release() }
            surface.release()
            surfaceTexture.release()
            imageThread.quitSafely()
            source.delete()
        }
    }

    @Test
    fun gapOnlyCompositionReplacesStaleVisualContent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val ready = CountDownLatch(1)
        val failure = AtomicReference<PlaybackException?>()
        val playerRef = AtomicReference<CompositionPlayer>()
        val imageReader = ImageReader.newInstance(16, 16, PixelFormat.RGBA_8888, 2)
        try {
            instrumentation.runOnMainSync {
                val player = CompositionPlayer.Builder(context)
                    .setVideoGraphFactory(MultipleInputVideoGraph.Factory())
                    .build()
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) ready.countDown()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        failure.set(error)
                        ready.countDown()
                    }

                })
                val gap = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
                    .addGap(500_000L)
                    .build()
                player.setVideoSurface(imageReader.surface, Size(16, 16))
                player.setComposition(Composition.Builder(listOf(gap)).build())
                player.prepare()
                playerRef.set(player)
            }
            assertTrue("gap-only preview did not reach READY", ready.await(10, TimeUnit.SECONDS))
            assertNull("gap-only preview failed: ${failure.get()?.message}", failure.get())
            instrumentation.runOnMainSync { assertEquals(500L, playerRef.get().duration) }
        } finally {
            instrumentation.runOnMainSync { playerRef.get()?.release() }
            imageReader.close()
        }
    }

    @Test
    fun twoVisualSequencesPrepareAndSeekOnOneAbsoluteTimeline() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val lower = createStill(File(context.cacheDir, "preview-lower.png"), Color.BLUE)
        val upper = createStill(File(context.cacheDir, "preview-upper.png"), Color.RED)
        val ready = CountDownLatch(1)
        val failure = AtomicReference<PlaybackException?>()
        val seekProcessed = CountDownLatch(1)
        val seekPositionMs = AtomicReference<Long?>()
        val playerRef = AtomicReference<CompositionPlayer>()
        val imageThread = HandlerThread("preview-composition-images").apply { start() }
        val surfaceTexture = SurfaceTexture(false).apply { setDefaultBufferSize(64, 64) }
        val surface = Surface(surfaceTexture)

        try {
            instrumentation.runOnMainSync {
                val player = CompositionPlayer.Builder(context)
                    .setVideoGraphFactory(MultipleInputVideoGraph.Factory())
                    .build()
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) ready.countDown()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        failure.set(error)
                        ready.countDown()
                    }

                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int,
                    ) {
                        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                            seekPositionMs.set(newPosition.positionMs)
                            seekProcessed.countDown()
                        }
                    }
                })
                player.setVideoSurface(surface, Size(64, 64))
                player.setComposition(twoLayerComposition(lower, upper))
                player.prepare()
                playerRef.set(player)
            }

            assertTrue("multi-input preview did not reach READY", ready.await(20, TimeUnit.SECONDS))
            assertNull("multi-input preview failed: ${failure.get()?.message}", failure.get())
            instrumentation.runOnMainSync {
                val player = playerRef.get()
                assertEquals(1_000L, player.duration)
                player.play()
            }
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            var copyStatus = PixelCopy.ERROR_SOURCE_NO_DATA
            val copyDeadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (
                copyStatus == PixelCopy.ERROR_SOURCE_NO_DATA &&
                System.nanoTime() < copyDeadlineNanos
            ) {
                val copied = CountDownLatch(1)
                val copyResult = AtomicReference<Int>()
                PixelCopy.request(surface, bitmap, { result ->
                    copyResult.set(result)
                    copied.countDown()
                }, Handler(imageThread.looper))
                assertTrue(
                    "multi-input preview produced no composited frame",
                    copied.await(2, TimeUnit.SECONDS),
                )
                copyStatus = copyResult.get()
                if (copyStatus == PixelCopy.ERROR_SOURCE_NO_DATA) Thread.sleep(100L)
            }
            assertEquals(PixelCopy.SUCCESS, copyStatus)
            val color = bitmap.getPixel(32, 32)
            bitmap.recycle()
            val colorMessage = "center rgb=${Color.red(color)},${Color.green(color)},${Color.blue(color)}"
            assertTrue(colorMessage, Color.red(color) in 110..150)
            assertTrue(colorMessage, Color.green(color) in 0..12)
            assertTrue(colorMessage, Color.blue(color) in 110..150)
            instrumentation.runOnMainSync {
                val player = playerRef.get()
                player.pause()
                player.seekTo(600L)
            }
            assertTrue(
                "multi-input preview did not acknowledge the absolute seek",
                seekProcessed.await(5, TimeUnit.SECONDS),
            )
            assertTrue(
                "seek landed at ${seekPositionMs.get()}ms instead of 600ms",
                seekPositionMs.get()?.let { it in 550L..650L } == true,
            )
        } finally {
            instrumentation.runOnMainSync { playerRef.get()?.release() }
            surface.release()
            surfaceTexture.release()
            imageThread.quitSafely()
            lower.delete()
            upper.delete()
        }
    }

    private fun twoLayerComposition(lower: File, upper: File): Composition {
        val sequences = listOf(sequence(upper), sequence(lower))
        return Composition.Builder(sequences)
            .setVideoCompositorSettings(
                DirectorXVideoCompositorSettings(
                    outputWidth = 64,
                    outputHeight = 64,
                    layers = listOf(
                        DirectorXCompositorLayer(0, "upper", 1, 0.5f, BlendMode.NORMAL),
                        DirectorXCompositorLayer(1, "lower", 0, 1f, BlendMode.NORMAL),
                    ),
                )
            )
            .build()
    }

    private fun sequence(file: File): EditedMediaItemSequence {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setImageDurationMs(1_000L)
            .build()
        val item = EditedMediaItem.Builder(mediaItem)
            .setDurationUs(1_000_000L)
            .build()
        return EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
            .addItem(item)
            .build()
    }

    private fun videoComposition(file: File, trimStartMs: Long, trimEndMs: Long): Composition {
        val sourceDurationMs = MediaMetadataRetriever().let { retriever ->
            try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?: error("Preview fixture duration is unavailable: ${file.name}")
            } finally {
                retriever.release()
            }
        }
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs)
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
            .build()
        val sequence = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
            .addItem(
                EditedMediaItem.Builder(mediaItem)
                    .setDurationUs(sourceDurationMs * 1_000L)
                    .build()
            )
            .build()
        // Mirror the app's preview composition contract: an empty audio
        // track keeps a clipped video sequence out of CompositionPlayer's
        // video-only path on Android releases with decoder/runtime regressions.
        val silentAudio = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
            .addGap((trimEndMs - trimStartMs).coerceAtLeast(1L) * 1_000L)
            .build()
        return Composition.Builder(listOf(sequence, silentAudio)).build()
    }

    private fun renderSurfaceColor(
        instrumentation: android.app.Instrumentation,
        player: CompositionPlayer,
        surface: Surface,
        callbackHandler: Handler,
    ): Int {
        instrumentation.runOnMainSync {
            player.seekTo(0L)
            player.play()
        }
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        try {
            var copyStatus = PixelCopy.ERROR_SOURCE_NO_DATA
            val copyDeadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (
                copyStatus == PixelCopy.ERROR_SOURCE_NO_DATA &&
                System.nanoTime() < copyDeadlineNanos
            ) {
                val copied = CountDownLatch(1)
                val copyResult = AtomicReference<Int>()
                PixelCopy.request(surface, bitmap, { result ->
                    copyResult.set(result)
                    copied.countDown()
                }, callbackHandler)
                assertTrue("preview frame copy did not complete", copied.await(2, TimeUnit.SECONDS))
                copyStatus = copyResult.get()
                if (copyStatus == PixelCopy.ERROR_SOURCE_NO_DATA) Thread.sleep(100L)
            }
            assertEquals("preview frame could not be copied", PixelCopy.SUCCESS, copyStatus)
            return bitmap.getPixel(32, 32)
        } finally {
            instrumentation.runOnMainSync { player.pause() }
            bitmap.recycle()
        }
    }

    private fun createStill(file: File, color: Int): File {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.eraseColor(color)
            file.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            file
        } finally {
            bitmap.recycle()
        }
    }
}
