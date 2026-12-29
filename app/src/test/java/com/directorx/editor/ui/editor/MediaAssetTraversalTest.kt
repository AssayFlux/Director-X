package com.directorx.editor.ui.editor

import android.net.FakeUri
import com.directorx.editor.model.Clip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MediaAssetTraversalTest {
    @Test
    fun inventoryTraversalReturnsNestedLeafSourcesOnly() {
        val leafA = Clip(id = "a", sourceUri = FakeUri, sourceDurationMs = 100L, timelineStartMs = 0L)
        val leafB = Clip(id = "b", sourceUri = FakeUri, sourceDurationMs = 100L, timelineStartMs = 0L)
        val nested = Clip(
            id = "nested",
            sourceUri = FakeUri,
            sourceDurationMs = 100L,
            timelineStartMs = 0L,
            isCompound = true,
            compoundClips = listOf(leafB),
        )
        val root = Clip(
            id = "root",
            sourceUri = FakeUri,
            sourceDurationMs = 100L,
            timelineStartMs = 0L,
            isCompound = true,
            compoundClips = listOf(leafA, nested),
        )

        assertEquals(listOf("a", "b"), collectLeafMediaClips(listOf(root)).map { it.id })
    }

    @Test
    fun mapTraversalChangesLeavesAndPreservesCompoundContainers() {
        val leaf = Clip(id = "leaf", sourceUri = FakeUri, sourceDurationMs = 100L, timelineStartMs = 0L)
        val root = Clip(
            id = "root",
            sourceUri = FakeUri,
            sourceDurationMs = 100L,
            timelineStartMs = 0L,
            isCompound = true,
            compoundClips = listOf(leaf),
        )
        val mapped = mapLeafMediaClips(listOf(root)) { it.copy(name = "updated") }.single()

        assertEquals("root", mapped.id)
        assertEquals("updated", mapped.compoundClips.single().name)
        assertSame(leaf.sourceUri, mapped.compoundClips.single().sourceUri)
    }
}
