package com.directorx.editor.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioModelPreprocessorTest {
    @Test
    fun convertsEightKhzMonoToSixteenKhz() {
        runBlocking {
            val source = ShortArray(8_000) { if (it % 2 == 0) 8_000 else -8_000 }
            val converted = AudioModelPreprocessor.toMono16k(source, 8_000, 1)
            assertEquals(16_000, converted.size)
            assertTrue(converted.all { it.isFinite() && it in -1f..1f })
        }
    }

    @Test
    fun downmixesInterleavedStereoBeforeResampling() {
        runBlocking {
            val source = ShortArray(4) { index -> if (index % 2 == 0) 16_384 else -16_384 }
            val converted = AudioModelPreprocessor.toMono16k(source, 16_000, 2)
            assertEquals(2, converted.size)
            assertEquals(0f, converted[0], 0.0001f)
            assertEquals(0f, converted[1], 0.0001f)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAudioLongerThanFiveMinutes() {
        runBlocking {
            AudioModelPreprocessor.toMono16k(ShortArray(16_000 * 60 * 5 + 1), 16_000, 1)
        }
    }

    @Test
    fun emptyInputStaysEmpty() {
        runBlocking {
            assertTrue(AudioModelPreprocessor.toMono16k(ShortArray(0), 16_000, 1).isEmpty())
        }
    }
}