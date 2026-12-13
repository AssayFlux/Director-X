package com.directorx.editor.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class AutoSavePayloadSizeTest {
    @Test
    fun acceptsPayloadOneByteBelowLimit() {
        val payload = "x".repeat(9)
        assertEquals(9, encodeAutoSavePayload(payload, 10).size)
    }

    @Test
    fun acceptsPayloadExactlyAtLimit() {
        val payload = "x".repeat(10)
        assertEquals(10, encodeAutoSavePayload(payload, 10).size)
    }

    @Test
    fun rejectsPayloadOneByteAboveLimit() {
        try {
            encodeAutoSavePayload("x".repeat(11), 10)
            fail("Expected oversized payload to be rejected")
        } catch (_: IOException) {
            // Expected: writer must reject before touching the recovery files.
        }
    }

    @Test
    fun measuresUtf8BytesRatherThanKotlinCharacters() {
        val payload = "éé"
        val encoded = encodeAutoSavePayload(payload, 4)
        assertArrayEquals(byteArrayOf(0xC3.toByte(), 0xA9.toByte(), 0xC3.toByte(), 0xA9.toByte()), encoded)
        try {
            encodeAutoSavePayload(payload, 3)
            fail("Expected multibyte UTF-8 payload to exceed the byte limit")
        } catch (_: IOException) {
            // Expected.
        }
    }
}
