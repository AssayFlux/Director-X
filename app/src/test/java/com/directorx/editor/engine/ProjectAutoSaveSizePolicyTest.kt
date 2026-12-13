package com.directorx.editor.engine

import org.junit.Assert.assertThrows
import org.junit.Test

class ProjectAutoSaveSizePolicyTest {
    @Test
    fun acceptsPayloadImmediatelyBelowLimit() {
        validateAutoSavePayloadSize("a".repeat(24), maxBytes = 25L)
    }

    @Test
    fun acceptsPayloadAtLimit() {
        validateAutoSavePayloadSize("a".repeat(25), maxBytes = 25L)
    }

    @Test
    fun rejectsPayloadOneByteAboveLimitBeforePromotion() {
        assertThrows(java.io.IOException::class.java) {
            validateAutoSavePayloadSize("a".repeat(26), maxBytes = 25L)
        }
    }

    @Test
    fun measuresUtf8BytesRatherThanUtf16CharacterCount() {
        assertThrows(java.io.IOException::class.java) {
            validateAutoSavePayloadSize("éé", maxBytes = 3L)
        }
        validateAutoSavePayloadSize("é", maxBytes = 2L)
    }
}
