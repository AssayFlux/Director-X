package com.directorx.editor.nativeengine

import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Pcm16WavMixerTest {
    @Test
    fun mixesAlignedTracksAndAppliesBoundedPeakNormalization() {
        val root = java.nio.file.Files.createTempDirectory("moli-wave-mix-test-").toFile()
        try {
            val first = File(root, "first.wav")
            val second = File(root, "second.wav")
            val output = File(root, "mixed.wav")
            writeMonoWav(first, shortArrayOf(10_000, -10_000))
            writeMonoWav(second, shortArrayOf(10_000, -10_000))

            val result = Pcm16WavMixer.mix(
                sources = listOf(Pcm16WavSource(first), Pcm16WavSource(second)),
                output = output,
                sampleRate = 8_000,
                channels = 1,
                targetPeakDbfs = -1.0,
            )

            assertTrue(output.isFile)
            assertEquals(2L, result.frames)
            assertEquals(1, result.channels)
            assertTrue(result.appliedGainDb > 0.0)
            RandomAccessFile(output, "r").use { file ->
                file.seek(44L)
                val positive = readShortLe(file)
                val negative = readShortLe(file)
                assertTrue(positive in 29_000..29_300)
                assertEquals(-positive, negative)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun writeMonoWav(file: File, samples: ShortArray) {
        val dataBytes = samples.size * 2
        RandomAccessFile(file, "rw").use { out ->
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLe(out, 36 + dataBytes)
            out.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            writeIntLe(out, 16)
            writeShortLe(out, 1)
            writeShortLe(out, 1)
            writeIntLe(out, 8_000)
            writeIntLe(out, 16_000)
            writeShortLe(out, 2)
            writeShortLe(out, 16)
            out.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLe(out, dataBytes)
            samples.forEach { writeShortLe(out, it.toInt()) }
        }
    }

    private fun readShortLe(file: RandomAccessFile): Int {
        val low = file.readUnsignedByte()
        val high = file.readUnsignedByte()
        val raw = low or (high shl 8)
        return if (raw >= 0x8000) raw - 0x1_0000 else raw
    }

    private fun writeShortLe(file: RandomAccessFile, value: Int) {
        file.write(value and 0xff)
        file.write((value ushr 8) and 0xff)
    }

    private fun writeIntLe(file: RandomAccessFile, value: Int) {
        repeat(4) { index -> file.write((value ushr (index * 8)) and 0xff) }
    }
}
