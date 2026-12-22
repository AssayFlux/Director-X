package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class BoundedIoTest {

    @Test
    fun readUtf8WithByteLimit_readsUtf8TextWithinLimit() {
        val input = ByteArrayInputStream("ClearCut".toByteArray(Charsets.UTF_8))

        val result = readUtf8WithByteLimit(input, maxBytes = 16)

        assertEquals("ClearCut", result)
    }

    @Test
    fun readUtf8WithByteLimit_throwsWhenLimitExceeded() {
        val input = ByteArrayInputStream("0123456789".toByteArray(Charsets.UTF_8))

        val error = runCatching {
            readUtf8WithByteLimit(input, maxBytes = 5)
        }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun readUtf8WithByteLimit_preservesMultilingualTextAndStripsUtf8Bom() {
        val text = "বাংলা हिन्दी 日本語 café"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            text.toByteArray(Charsets.UTF_8)

        assertEquals(text, readUtf8WithByteLimit(ByteArrayInputStream(bytes), maxBytes = 256))
    }

    @Test
    fun readUtf8WithByteLimit_rejectsMalformedOrTruncatedUtf8() {
        val malformedInputs = listOf(
            byteArrayOf(0xC3.toByte(), 0x28), // Invalid continuation byte.
            byteArrayOf(0xE2.toByte(), 0x82.toByte()), // Truncated three-byte sequence.
            byteArrayOf(0xC0.toByte(), 0xAF.toByte()), // Overlong encoding.
        )

        malformedInputs.forEach { bytes ->
            val error = runCatching {
                readUtf8WithByteLimit(ByteArrayInputStream(bytes), maxBytes = 16)
            }.exceptionOrNull()

            assertTrue("Malformed UTF-8 must fail rather than insert replacement characters", error is IOException)
        }
    }

    @Test
    fun copyWithLimit_copiesBytesAndReturnsCount() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4))
        val output = ByteArrayOutputStream()

        val copied = copyWithLimit(input, output, maxBytes = 4)

        assertEquals(4L, copied)
        assertEquals(listOf<Byte>(1, 2, 3, 4), output.toByteArray().toList())
    }

    @Test
    fun copyWithLimit_stopsWhenLimitExceeded() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6))
        val output = ByteArrayOutputStream()

        val error = runCatching {
            copyWithLimit(input, output, maxBytes = 5)
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertTrue(output.size() <= 5)
    }
}
