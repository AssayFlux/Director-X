
package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Siglip2ModelPackageStorageTest {
    @Test
    fun interruptedSwapRestoresPreviousInstallWhenCurrentTargetIsInvalid() {
        val root = Files.createTempDirectory("siglip2-recovery").toFile()
        val target = File(root, "siglip2")
        val backup = File(root, ".siglip2-previous")
        try {
            target.mkdirs()
            File(target, "partial").writeBytes(ByteArray(3))
            backup.mkdirs()
            File(backup, ".verified-package").writeText("verified")
            assertTrue(recoverInterruptedSiglip2Install(target, backup, targetIsValid = false))
            assertTrue(File(target, ".verified-package").isFile)
            assertFalse(backup.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun validNewInstallDeletesStaleBackup() {
        val root = Files.createTempDirectory("siglip2-backup-cleanup").toFile()
        val target = File(root, "siglip2")
        val backup = File(root, ".siglip2-previous")
        try {
            target.mkdirs()
            backup.mkdirs()
            File(backup, "old.bin").writeBytes(ByteArray(8))
            assertTrue(recoverInterruptedSiglip2Install(target, backup, targetIsValid = true))
            assertFalse(backup.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun siglip2ResumeMetadataIsDurableAndBoundToItsPinnedSource() {
        val root = Files.createTempDirectory("siglip2-resume-meta").toFile()
        val metadata = File(root, "archive.resume.meta")
        try {
            ModelDownloadManager.writeResumeMetadata(
                metadata,
                "https://models.example/siglip2.zip",
                "\"immutable-etag\"",
                1_024L,
            )
            assertEquals(
                ModelDownloadManager.ResumeMetadata("\"immutable-etag\"", 1_024L),
                ModelDownloadManager.readResumeMetadata(metadata, "https://models.example/siglip2.zip"),
            )
            assertEquals(
                null,
                ModelDownloadManager.readResumeMetadata(metadata, "https://models.example/other.zip"),
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun removalDeletesInstalledAndInterruptedPackageArtifactsAndCountsBytes() {
        val root = Files.createTempDirectory("siglip2-remove").toFile()
        val installed = File(root, "installed").apply { mkdirs() }
        val staging = File(root, "staging").apply { mkdirs() }
        val backup = File(root, "backup").apply { mkdirs() }
        val archive = File(root, "archive.part")
        val tokenizer = File(root, "tokenizer.part")
        try {
            File(installed, "model.bin").writeBytes(ByteArray(10))
            File(staging, "partial.bin").writeBytes(ByteArray(7))
            File(backup, "old.bin").writeBytes(ByteArray(5))
            archive.writeBytes(ByteArray(3))
            tokenizer.writeBytes(ByteArray(2))
            val freed = deleteSiglip2PackageArtifacts(listOf(installed, staging, backup, archive, tokenizer))
            assertEquals(27L, freed)
            assertFalse(installed.exists() || staging.exists() || backup.exists() || archive.exists() || tokenizer.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
