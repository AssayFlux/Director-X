package com.directorx.editor.engine

import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

class ModelDownloadManagerTest {

    @Test
    fun isValidModelFile_requiresFileAtMinimumSize() {
        val dir = Files.createTempDirectory("clearcut-model-test").toFile()
        val model = File(dir, "model.onnx")
        try {
            model.writeBytes(ByteArray(16))

            assertTrue(ModelDownloadManager.isValidModelFile(model, minimumBytes = 16))
            assertFalse(ModelDownloadManager.isValidModelFile(model, minimumBytes = 17))
            assertFalse(ModelDownloadManager.isValidModelFile(File(dir, "missing.onnx"), minimumBytes = 1))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun diskBytesIncludingStagingCountsPublishedAndInterruptedTempFilesOnlyForTarget() {
        val dir = Files.createTempDirectory("clearcut-model-storage").toFile()
        val target = File(dir, "model.onnx")
        try {
            target.writeBytes(ByteArray(10))
            File(dir, "model.onnx.123.tmp").writeBytes(ByteArray(7))
            File(dir, "other.onnx.456.tmp").writeBytes(ByteArray(99))
            assertEquals(17L, ModelDownloadManager.diskBytesIncludingStaging(target))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun validateDownloadedFile_rejectsEmptyIncompleteAndUndersizedFiles() {
        val dir = Files.createTempDirectory("clearcut-model-validation").toFile()
        val model = File(dir, "model.onnx")
        try {
            model.writeBytes(ByteArray(0))
            assertThrows(java.io.IOException::class.java) {
                ModelDownloadManager.validateDownloadedFile(model, 1, null, "test model")
            }

            model.writeBytes(ByteArray(8))
            assertThrows(java.io.IOException::class.java) {
                ModelDownloadManager.validateDownloadedFile(model, 4, 9, "test model")
            }
            assertThrows(java.io.IOException::class.java) {
                ModelDownloadManager.validateDownloadedFile(model, 9, null, "test model")
            }

            ModelDownloadManager.validateDownloadedFile(model, 8, 8, "test model")
        } finally {
            dir.deleteRecursively()
        }
    }

    // --- R5.9b non-bypassable checksum verification ---

    @Test
    fun isValidModelFile_requireChecksumWithNoSha256_returnsFalse() {
        val dir = Files.createTempDirectory("clearcut-r59b-no-hash").toFile()
        val model = File(dir, "model.onnx").apply { writeBytes(ByteArray(32)) }
        try {
            // Legacy lenient mode: null sha + minimum met → true.
            assertTrue(
                ModelDownloadManager.isValidModelFile(
                    file = model,
                    minimumBytes = 16,
                    expectedSha256 = null,
                    requireChecksum = false,
                )
            )
            // R5.9b strict mode: null sha + minimum met → false (no integrity proof).
            assertFalse(
                ModelDownloadManager.isValidModelFile(
                    file = model,
                    minimumBytes = 16,
                    expectedSha256 = null,
                    requireChecksum = true,
                )
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyChecksumOrDelete_failsClosedOnMissingHash() {
        val dir = Files.createTempDirectory("clearcut-r59b-explicit").toFile()
        val model = File(dir, "model.onnx").apply { writeBytes(ByteArray(64)) }
        try {
            assertFalse(
                ModelDownloadManager.verifyChecksumOrDelete(
                    file = model,
                    minimumBytes = 32,
                    expectedSha256 = null,
                )
            )
            // File is NOT deleted just because the hash was missing — only on
            // a real mismatch. Missing hash = block load, but cached bytes stay
            // so a future SHA-256 fill in docs/models.md can validate without
            // a re-download.
            assertTrue(model.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyChecksumOrDelete_acceptsMatchingHash() {
        val dir = Files.createTempDirectory("clearcut-r59b-match").toFile()
        val model = File(dir, "model.onnx").apply { writeBytes("hello".toByteArray()) }
        // sha256("hello") = 2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824
        try {
            assertTrue(
                ModelDownloadManager.verifyChecksumOrDelete(
                    file = model,
                    minimumBytes = 1,
                    expectedSha256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                )
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyChecksumOrDelete_deletesOnMismatch() {
        val dir = Files.createTempDirectory("clearcut-r59b-mismatch").toFile()
        val model = File(dir, "model.onnx").apply { writeBytes("world".toByteArray()) }
        try {
            val ok = ModelDownloadManager.verifyChecksumOrDelete(
                file = model,
                minimumBytes = 1,
                expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
            )
            assertFalse(ok)
            // Mismatched file IS deleted so a subsequent retry re-downloads.
            assertFalse(model.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun estimateTotalBytes_sumsValidatedEstimates() {
        val files = listOf(
            ModelDownloadManager.ModelFile(
                url = "https://example.com/a.onnx",
                targetFile = File("a.onnx"),
                minimumBytes = 100,
                estimatedBytes = 100,
                maxBytes = 125
            ),
            ModelDownloadManager.ModelFile(
                url = "https://example.com/b.onnx",
                targetFile = File("b.onnx"),
                minimumBytes = 100,
                estimatedBytes = 250,
                maxBytes = 300
            )
        )

        assertEquals(350, ModelDownloadManager.estimateTotalBytes(files))
    }

    @Test
    fun declaredLengthOverMaximumIsRejectedBeforeStreaming() {
        assertThrows(IOException::class.java) {
            ModelDownloadManager.validateDeclaredLength(
                serverLength = 11L,
                maxBytes = 10L,
                displayName = "bounded model"
            )
        }
        ModelDownloadManager.validateDeclaredLength(-1L, 10L, "chunked model")
        ModelDownloadManager.validateDeclaredLength(10L, 10L, "exact model")
    }

    @Test
    fun chunkedTransferAbortsAtCeilingWithoutPublishingPartialModel() = runBlocking {
        val dir = Files.createTempDirectory("clearcut-model-cap").toFile()
        val temp = File(dir, "model.tmp")
        try {
            assertThrows(IOException::class.java) {
                runBlocking {
                    ModelDownloadManager.writeDownloadTemp(
                        tempFile = temp,
                        input = ByteArrayInputStream(ByteArray(11)),
                        maxBytes = 10L
                    )
                }
            }
            assertTrue(temp.exists())
            assertEquals(0L, temp.length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun interruptedTransferPreservesPrefixAndRetryAppendsRemainingBytes() = runBlocking {
        val dir = Files.createTempDirectory("clearcut-model-resume").toFile()
        val partial = File(dir, "model.onnx.resume.tmp")
        try {
            val interrupted = object : InputStream() {
                private var sent = false
                override fun read(): Int = -1
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (sent) throw IOException("simulated connection drop")
                    sent = true
                    val prefix = byteArrayOf(1, 2, 3, 4)
                    System.arraycopy(prefix, 0, buffer, offset, prefix.size)
                    return prefix.size
                }
            }
            assertThrows(IOException::class.java) {
                runBlocking {
                    ModelDownloadManager.writeDownloadTemp(partial, interrupted, maxBytes = 8L)
                }
            }
            assertEquals(listOf<Byte>(1, 2, 3, 4), partial.readBytes().toList())

            val appended = ModelDownloadManager.writeDownloadTemp(
                tempFile = partial,
                input = ByteArrayInputStream(byteArrayOf(5, 6, 7, 8)),
                maxBytes = 4L,
                append = true,
            )
            assertEquals(4L, appended)
            assertEquals(listOf<Byte>(1, 2, 3, 4, 5, 6, 7, 8), partial.readBytes().toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun resumeMetadataIsBoundToExactUrlAndStrongValidator() {
        val dir = Files.createTempDirectory("clearcut-model-resume-meta").toFile()
        val metadata = File(dir, "model.onnx.resume.meta")
        try {
            ModelDownloadManager.writeResumeMetadata(
                file = metadata,
                url = "https://models.example/model.onnx",
                validator = "\"release-v1\"",
                totalBytes = 8L,
            )
            assertEquals(
                ModelDownloadManager.ResumeMetadata("\"release-v1\"", 8L),
                ModelDownloadManager.readResumeMetadata(metadata, "https://models.example/model.onnx"),
            )
            assertEquals(null, ModelDownloadManager.readResumeMetadata(metadata, "https://models.example/other.onnx"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun contentRangeMustMatchRequestedOffsetAndValidTotal() {
        assertEquals(100L, ModelDownloadManager.validateContentRange("bytes 40-99/100", 40L))
        assertThrows(IOException::class.java) {
            ModelDownloadManager.validateContentRange("bytes 39-99/100", 40L)
        }
        assertThrows(IOException::class.java) {
            ModelDownloadManager.validateContentRange("bytes 40-99/99", 40L)
        }
        assertThrows(IOException::class.java) {
            ModelDownloadManager.validateContentRange("invalid", 40L)
        }
    }

    @Test
    fun exactBoundarySucceedsAndProgressNeverExceedsCeiling() = runBlocking {
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()

        val copied = ModelDownloadManager.copyWithByteCeiling(
            input = ByteArrayInputStream(ByteArray(10)),
            output = output,
            maxBytes = 10L,
            onBytesCopied = progress::add
        )

        assertEquals(10L, copied)
        assertEquals(10, output.size())
        assertTrue(progress.all { it in 0L..10L })
        assertEquals(10L, progress.last())
    }

    @Test
    fun cancellationDuringTransferFsyncsAndPreservesTheDownloadedPrefix() = runBlocking {
        val dir = Files.createTempDirectory("clearcut-model-cancel-mid-transfer").toFile()
        val temp = File(dir, "model.onnx.tmp")
        try {
            val job = launch {
                val currentJob = coroutineContext[Job]!!
                ModelDownloadManager.writeDownloadTemp(
                    tempFile = temp,
                    input = ByteArrayInputStream(ByteArray(32_768) { it.toByte() }),
                    maxBytes = 32_768L,
                    onBytesCopied = { copied ->
                        if (copied >= 8_192L) currentJob.cancel()
                    },
                )
            }
            job.join()

            assertTrue(job.isCancelled)
            assertEquals(8_192L, temp.length())
            assertEquals(ByteArray(8_192) { it.toByte() }.toList(), temp.readBytes().toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cancellationPreservesPartialTempForResume() = runBlocking {
        val dir = Files.createTempDirectory("clearcut-model-cancel").toFile()
        val temp = File(dir, "model.tmp").apply { writeText("partial") }
        try {
            val job = launch {
                coroutineContext.cancel()
                ModelDownloadManager.writeDownloadTemp(
                    tempFile = temp,
                    input = ByteArrayInputStream(ByteArray(10)),
                    maxBytes = 10L,
                    append = true,
                )
            }
            job.join()
            assertTrue(job.isCancelled)
            assertTrue(temp.exists())
            assertEquals("partial", temp.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
