package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguageRegistryTest {
    @Test
    fun registryContainsExactlyThe36ProductTargets() {
        assertEquals(36, SubtitleLanguageRegistry.all.size)
        assertEquals(36, SubtitleLanguageRegistry.all.map { it.tag }.distinct().size)
        assertEquals(12, SubtitleLanguageRegistry.byPriority(SubtitleLanguageRegistry.Priority.P0).size)
        assertEquals(24, SubtitleLanguageRegistry.byPriority(SubtitleLanguageRegistry.Priority.P1).size)
    }

    @Test
    fun rtlTargetsAreExplicit() {
        assertEquals(
            setOf("ar", "ur", "fa", "he"),
            SubtitleLanguageRegistry.rightToLeft().map { it.tag }.toSet(),
        )
    }

    @Test
    fun registryReflectsMultilingualAsrButNotTranslation() {
        val mapped = SubtitleLanguageRegistry.all.filter { it.whisperCandidateCode != null }
        val unmapped = SubtitleLanguageRegistry.all.filter { it.whisperCandidateCode == null }
        assertTrue(mapped.isNotEmpty())
        assertTrue(mapped.all {
            it.asrAvailability == SubtitleLanguageRegistry.AsrAvailability.ACTIVE_MULTILINGUAL
        })
        assertTrue(unmapped.all {
            it.asrAvailability == SubtitleLanguageRegistry.AsrAvailability.NOT_INTEGRATED
        })
        assertTrue(
            SubtitleLanguageRegistry.all.all {
                it.translationAvailability == SubtitleLanguageRegistry.TranslationAvailability.NOT_INTEGRATED
            },
        )
    }

    @Test
    fun languageTokensAreExplicitAndScriptAliasesShareWhisperCodes() {
        assertEquals("zh", SubtitleLanguageRegistry.find("zh-Hans")?.whisperCandidateCode)
        assertEquals("zh", SubtitleLanguageRegistry.find("zh-Hant")?.whisperCandidateCode)
        assertEquals("mr", SubtitleLanguageRegistry.find("mr")?.whisperCandidateCode)
        assertEquals("tl", SubtitleLanguageRegistry.find("fil")?.whisperCandidateCode)
        assertNotNull(SubtitleLanguageRegistry.find("en"))
        assertFalse(SubtitleLanguageRegistry.find("EN") != null)
    }
}
