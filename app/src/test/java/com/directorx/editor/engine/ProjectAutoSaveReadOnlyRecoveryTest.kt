package com.directorx.editor.engine

import com.directorx.editor.model.Project
import com.directorx.editor.model.TrackType
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ProjectAutoSaveReadOnlyRecoveryTest {

    private val context = RuntimeEnvironment.getApplication()
    private val autoSaveDir = File(context.filesDir, "autosave")
    private val projectIds = listOf(
        "recovery-partial-read-only",
        "recovery-corrupt-read-only",
        "recovery-future-read-only",
        "recovery-diagnostic-read-only",
        "recovery-backup-only",
        "recovery-explicit-commit",
        "recovery-interrupted-temp",
        "recovery-invalid-temp",
        "recovery-room-commit-journal",
        "recovery-room-commit-success",
    )

    @Before
    fun setUp() {
        autoSaveDir.mkdirs()
        clearTestArtifacts()
    }

    @After
    fun tearDown() {
        clearTestArtifacts()
    }

    @Test
    fun partialOpenPreservesPrimaryBackupAndTemp() = runBlocking {
        val projectId = projectIds[0]
        val files = writeArtifacts(
            projectId = projectId,
            primaryContents = partialRecoveryJson(projectId),
            backupContents = validDocumentJson(projectId),
        )
        val before = files.associateWith(::snapshot)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded && outcome.report.isPartial)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun corruptOpenPreservesPrimaryBackupAndTemp() = runBlocking {
        val projectId = projectIds[1]
        val files = writeArtifacts(
            projectId = projectId,
            primaryContents = "{not-json",
            backupContents = validDocumentJson(projectId),
        )
        val before = files.associateWith(::snapshot)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Corrupt)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun futureSchemaOpenPreservesPrimaryBackupAndTemp() = runBlocking {
        val projectId = projectIds[2]
        val futureVersion = AutoSaveState.FORMAT_VERSION + 1
        val files = writeArtifacts(
            projectId = projectId,
            primaryContents = JSONObject().apply {
                put("version", futureVersion)
                put("schemaVersion", futureVersion)
                put("projectId", projectId)
            }.toString(),
            backupContents = validDocumentJson(projectId),
        )
        val before = files.associateWith(::snapshot)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.FutureSchema)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun legacyDiagnosticReadPreservesEveryArtifact() = runBlocking {
        val projectId = projectIds[3]
        val files = writeArtifacts(
            projectId = projectId,
            primaryContents = validDocumentJson(projectId),
            backupContents = validDocumentJson(projectId),
        )
        val before = files.associateWith(::snapshot)

        val state = ProjectAutoSave(context).loadRecoveryData(projectId)

        assertNotNull(state)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun backupOnlyOpenReadsWithoutPromotingOrDeletingIt() = runBlocking {
        val projectId = projectIds[4]
        val primary = artifact(projectId, "json")
        val backup = artifact(projectId, "bak").apply { writeText(validDocumentJson(projectId)) }
        val backupBefore = snapshot(backup)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertFalse(primary.exists())
        assertArtifactsUnchanged(mapOf(backup to backupBefore))
    }

    @Test
    fun completeInterruptedTempIsRecoveredBeforeOlderPrimary() = runBlocking {
        val projectId = projectIds[6]
        val files = listOf(
            artifact(projectId, "json").apply { writeText(validDocumentJson(projectId, "Previous")) },
            artifact(projectId, "bak").apply { writeText(validDocumentJson(projectId, "Backup")) },
            artifact(projectId, "tmp").apply { writeText(validDocumentJson(projectId, "Interrupted")) },
        )
        val before = files.associateWith(::snapshot)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Interrupted", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun tempOnlyRecoveryIsDiscoverableAndReadWithoutPromotion() = runBlocking {
        val projectId = projectIds[6]
        val temp = artifact(projectId, "tmp").apply {
            writeText(validDocumentJson(projectId, "InterruptedOnly"))
        }
        val before = snapshot(temp)
        val autoSave = ProjectAutoSave(context)

        assertTrue(autoSave.hasRecoveryData(projectId))
        val outcome = autoSave.loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("InterruptedOnly", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
        assertArtifactsUnchanged(mapOf(temp to before))
    }

    @Test
    fun corruptInterruptedTempFallsBackToCommittedPrimaryWithoutMutatingArtifacts() = runBlocking {
        val projectId = projectIds[7]
        val files = listOf(
            artifact(projectId, "json").apply { writeText(validDocumentJson(projectId, "Committed")) },
            artifact(projectId, "bak").apply { writeText(validDocumentJson(projectId, "Backup")) },
            artifact(projectId, "tmp").apply { writeText("{incomplete") },
        )
        val before = files.associateWith(::snapshot)

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Committed", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
        assertArtifactsUnchanged(before)
    }

    @Test
    fun pendingRoomCommitJournalRecoversCompleteDocumentAfterDatabaseFailure() = runBlocking {
        val projectId = projectIds[8]
        val autoSave = ProjectAutoSave(context)
        autoSave.saveNow(ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Older primary", updatedAt = 10L),
            state = AutoSaveState(projectId = projectId),
        ))
        val document = ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Journal snapshot", updatedAt = 20L),
            state = AutoSaveState(projectId = projectId),
        )

        val result = autoSave.commitDocument(document) { _ ->
            throw java.io.IOException("simulated Room write failure")
        }
        val journal = commitJournal(projectId)

        assertFalse(result.databaseSaved)
        assertFalse(result.autoSaveSaved)
        assertTrue(journal.isFile)
        assertTrue(autoSave.hasRecoveryData(projectId))
        val outcome = autoSave.loadRecoveryDataWithOutcome(projectId)
        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Journal snapshot", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
        assertTrue("read-only recovery must preserve the journal", journal.isFile)
    }

    @Test
    fun newerPeriodicAutosaveWinsOverAnOlderPendingCommitJournal() = runBlocking {
        val projectId = projectIds[8]
        commitJournal(projectId).writeText(validDocumentJson(projectId, "Older journal", updatedAt = 100L))
        artifact(projectId, "json").writeText(
            ProjectDocumentApplicator.encode(
                ProjectDocumentApplicator.capture(
                    project = Project(id = projectId, name = "Newer periodic autosave", updatedAt = 300L),
                    state = AutoSaveState(projectId = projectId),
                )
            )
        )

        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Newer periodic autosave", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
    }

    @Test
    fun syncedJournalTempIsRecoveredAfterProcessDeathBeforeJournalRename() = runBlocking {
        val projectId = projectIds[8]
        val journalTemp = commitJournalTemp(projectId).apply {
            writeText(validDocumentJson(projectId, "Synced journal temp"))
        }
        val autoSave = ProjectAutoSave(context)

        assertTrue(autoSave.hasRecoveryData(projectId))
        val outcome = autoSave.loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Synced journal temp", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
        assertTrue(journalTemp.isFile)
    }

    @Test
    fun delayedOlderAutosaveCannotReplaceNewerCommittedRevision() = runBlocking {
        val projectId = projectIds[9]
        val autoSave = ProjectAutoSave(context)
        val newest = ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Newest", updatedAt = 200L),
            state = AutoSaveState(projectId = projectId),
        )
        val delayed = ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Delayed stale snapshot", updatedAt = 100L),
            state = AutoSaveState(projectId = projectId),
        )

        val committed = autoSave.commitDocument(newest) { _ -> }
        assertTrue(committed.databaseSaved && committed.autoSaveSaved)
        var databaseRevision = ""
        val staleManualCommit = autoSave.commitDocument(delayed) { persisted ->
            databaseRevision = persisted.project.name
        }
        assertTrue(staleManualCommit.databaseSaved && staleManualCommit.autoSaveSaved)
        assertEquals("Newest", databaseRevision)
        assertTrue(autoSave.saveNow(delayed))
        val outcome = autoSave.loadRecoveryDataWithOutcome(projectId)

        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded)
        assertEquals("Newest", (outcome as ProjectAutoSave.LoadOutcome.Loaded).document?.project?.name)
    }

    @Test
    fun successfulRoomAndAutosaveCommitRemovesJournal() = runBlocking {
        val projectId = projectIds[9]
        val autoSave = ProjectAutoSave(context)
        val document = ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Committed snapshot"),
            state = AutoSaveState(projectId = projectId),
        )
        var databaseWritten = false

        val result = autoSave.commitDocument(document) { _ -> databaseWritten = true }

        assertTrue(databaseWritten)
        assertTrue(result.databaseSaved)
        assertTrue(result.autoSaveSaved)
        assertFalse(commitJournal(projectId).exists())
        assertTrue(artifact(projectId, "json").isFile)
    }

    @Test
    fun explicitRecoveredCommitReplacesPrimaryThenCleansBackup() = runBlocking {
        val projectId = projectIds[5]
        val primary = artifact(projectId, "json").apply { writeText(partialRecoveryJson(projectId)) }
        val backup = artifact(projectId, "bak").apply { writeText(validDocumentJson(projectId)) }
        artifact(projectId, "tmp").writeText("interrupted")
        val document = ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = "Recovered"),
            state = AutoSaveState(projectId = projectId),
        )

        val saved = ProjectAutoSave(context).saveNow(document)
        val outcome = ProjectAutoSave(context).loadRecoveryDataWithOutcome(projectId)

        assertTrue(saved)
        assertTrue(primary.isFile)
        assertFalse(backup.exists())
        assertTrue(outcome is ProjectAutoSave.LoadOutcome.Loaded && !outcome.report.isPartial)
    }

    private fun writeArtifacts(
        projectId: String,
        primaryContents: String,
        backupContents: String,
    ): List<File> = listOf(
        artifact(projectId, "json").apply { writeText(primaryContents) },
        artifact(projectId, "bak").apply { writeText(backupContents) },
        artifact(projectId, "tmp").apply { writeText("interrupted-temp") },
    )

    private fun validDocumentJson(
        projectId: String,
        name: String = "Valid",
        updatedAt: Long = System.currentTimeMillis(),
    ): String = ProjectDocumentApplicator.encode(
        ProjectDocumentApplicator.capture(
            project = Project(id = projectId, name = name, updatedAt = updatedAt),
            state = AutoSaveState(projectId = projectId),
        )
    )

    private fun partialRecoveryJson(projectId: String): String = JSONObject().apply {
        put("version", AutoSaveState.FORMAT_VERSION)
        put("schemaVersion", AutoSaveState.FORMAT_VERSION)
        put("projectId", projectId)
        put("tracks", JSONArray().put(JSONObject().apply {
            put("type", TrackType.VIDEO.name)
            put("index", 0)
            put("clips", JSONArray().put(JSONObject().apply {
                put("id", "broken-clip")
                put("sourceDurationMs", 5_000L)
                put("trimStartMs", 0L)
                put("trimEndMs", 5_000L)
                put("effects", JSONArray())
                put("keyframes", JSONArray())
            }))
        }))
    }.toString()

    private fun artifact(projectId: String, extension: String): File =
        File(autoSaveDir, "${autoSaveFileStem(projectId)}.$extension")

    private fun commitJournal(projectId: String): File {
        val directory = File(context.noBackupFilesDir, "project-commit-journal").apply { mkdirs() }
        return File(directory, "${autoSaveFileStem(projectId)}.txn")
    }

    private fun commitJournalTemp(projectId: String): File {
        val directory = File(context.noBackupFilesDir, "project-commit-journal").apply { mkdirs() }
        return File(directory, "${autoSaveFileStem(projectId)}.txn.tmp")
    }

    private fun clearTestArtifacts() {
        projectIds.forEach { projectId ->
            listOf("json", "bak", "tmp").forEach { extension ->
                artifact(projectId, extension).delete()
            }
            commitJournal(projectId).delete()
            commitJournalTemp(projectId).delete()
        }
    }

    private data class ArtifactSnapshot(
        val exists: Boolean,
        val bytes: ByteArray,
    )

    private fun snapshot(file: File): ArtifactSnapshot = ArtifactSnapshot(
        exists = file.exists(),
        bytes = if (file.exists()) file.readBytes() else byteArrayOf(),
    )

    private fun assertArtifactsUnchanged(before: Map<File, ArtifactSnapshot>) {
        before.forEach { (file, expected) ->
            assertTrue("Existence changed for ${file.name}", file.exists() == expected.exists)
            if (expected.exists) {
                assertArrayEquals("Contents changed for ${file.name}", expected.bytes, file.readBytes())
            }
        }
    }
}
