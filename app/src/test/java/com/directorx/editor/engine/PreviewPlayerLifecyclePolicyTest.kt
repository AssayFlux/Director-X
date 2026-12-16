package com.directorx.editor.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPlayerLifecyclePolicyTest {
    @Test
    fun healthyPlayerDoesNotRequireReplacement() {
        assertFalse(shouldReplacePreviewPlayer(graphInputEnded = false, playerHasError = false))
    }

    @Test
    fun endedGraphRequiresReplacement() {
        assertTrue(shouldReplacePreviewPlayer(graphInputEnded = true, playerHasError = false))
    }

    @Test
    fun decoderFailureRequiresReplacementEvenBeforeGraphEndIsObserved() {
        assertTrue(shouldReplacePreviewPlayer(graphInputEnded = false, playerHasError = true))
    }

    @Test
    fun eitherFailureSignalRequiresReplacement() {
        assertTrue(shouldReplacePreviewPlayer(graphInputEnded = true, playerHasError = true))
    }
}
