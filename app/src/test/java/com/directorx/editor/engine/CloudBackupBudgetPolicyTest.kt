package com.directorx.editor.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class CloudBackupBudgetPolicyTest {
    @Test
    fun measuresAllIncludedDatabaseAutosaveAndProfileFilesButExcludesAutosaveTemps() {
        val root = java.nio.file.Files.createTempDirectory("directorx-backup-budget-").toFile()
        try {
            val database = File(root, "databases").apply { mkdirs() }
            val autosave = File(root, "files/autosave").apply { mkdirs() }
            val profiles = File(root, "files/stabilization_profiles").apply { mkdirs() }
            File(database, "directorx.db").writeBytes(ByteArray(8))
            File(database, "directorx.db-wal").writeBytes(ByteArray(2))
            File(autosave, "project-a.json").writeBytes(ByteArray(3))
            File(autosave, "project-b.bak").writeBytes(ByteArray(4))
            File(autosave, "project-c.tmp").writeBytes(ByteArray(50))
            File(profiles, "active.json").writeBytes(ByteArray(5))
            File(profiles, "lens-a.ncstabilization").writeBytes(ByteArray(6))
            File(profiles, "active.json.tmp").writeBytes(ByteArray(50))

            val measured = CloudBackupBudgetPolicy.measure(database, autosave, profiles)

            assertEquals(10L, measured.databaseBytes)
            assertEquals(7L, measured.autoSaveBytes)
            assertEquals(11L, measured.stabilizationProfileBytes)
            assertEquals(28L, measured.totalBytes)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun projectedReplacementAccountsForOtherProjectsAndPreservesSafeBudgetBoundary() {
        val root = java.nio.file.Files.createTempDirectory("directorx-backup-budget-boundary-").toFile()
        try {
            val database = File(root, "databases").apply { mkdirs() }
            val autosave = File(root, "files/autosave").apply { mkdirs() }
            val profiles = File(root, "files/stabilization_profiles").apply { mkdirs() }
            File(database, "directorx.db").writeBytes(ByteArray(9_000_000))
            val primary = File(autosave, "project-a.json").apply { writeBytes(ByteArray(4_000_000)) }
            val backup = File(autosave, "project-a.bak").apply { writeBytes(ByteArray(1_000_000)) }
            File(autosave, "project-b.json").writeBytes(ByteArray(3_000_000))
            File(profiles, "active.json").writeBytes(ByteArray(3_000_000))

            val measured = CloudBackupBudgetPolicy.measure(database, autosave, profiles)
            assertEquals(20_000_000L, measured.totalBytes)
            assertTrue(measured.withinSafeBudget)

            val exactBoundary = CloudBackupBudgetPolicy.projectedBytesAfterReplacement(
                measured,
                listOf(primary, backup),
                5_000_000L,
            )
            assertEquals(20_000_000L, exactBoundary)
            CloudBackupBudgetPolicy.requireWithinSafeBudget(exactBoundary, measured)

            val oneByteOver = CloudBackupBudgetPolicy.projectedBytesAfterReplacement(
                measured,
                listOf(primary, backup),
                5_000_001L,
            )
            assertEquals(20_000_001L, oneByteOver)
            assertThrows(java.io.IOException::class.java) {
                CloudBackupBudgetPolicy.requireWithinSafeBudget(oneByteOver, measured)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun databaseOnlyOverBudgetBlocksRecoveryPromotion() {
        val snapshot = CloudBackupBudgetPolicy.Snapshot(
            databaseBytes = CloudBackupBudgetPolicy.SAFE_BUDGET_BYTES + 1L,
            autoSaveBytes = 0L,
            stabilizationProfileBytes = 0L,
        )
        assertFalse(snapshot.withinSafeBudget)
        assertThrows(java.io.IOException::class.java) {
            CloudBackupBudgetPolicy.requireWithinSafeBudget(snapshot.totalBytes, snapshot)
        }
    }
}
