package com.directorx.editor.engine

import com.directorx.editor.engine.db.ProjectDao
import com.directorx.editor.engine.db.toProjectMediaAssetEntities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single write owner for the canonical project document.
 *
 * Room and the recovery file remain separate stores. The production path uses
 * ProjectAutoSave's durable full-document journal to bridge the two writes;
 * callers receive one typed outcome and never have to manage recovery ordering.
 */
@Singleton
class ProjectPersistenceCoordinator internal constructor(
    private val databaseWriter: suspend (ProjectDocument) -> Unit,
    private val autoSaveWriter: suspend (ProjectDocument) -> Boolean,
    private val transactionalWriter: (suspend (ProjectDocument, suspend (ProjectDocument) -> Unit) -> ProjectAutoSave.CommitResult)? = null,
) {

    @Inject
    constructor(
        projectDao: ProjectDao,
        autoSave: ProjectAutoSave,
    ) : this(
        databaseWriter = { document: ProjectDocument ->
            projectDao.saveProjectWithMediaAssets(
                document.project,
                document.state.mediaAssets.toProjectMediaAssetEntities(document.project.id),
            )
        },
        autoSaveWriter = { document: ProjectDocument -> autoSave.saveNow(document) },
        transactionalWriter = { document, persistDatabase ->
            autoSave.commitDocument(document, persistDatabase)
        },
    )

    data class SaveResult(
        val databaseSaved: Boolean,
        val autoSaveAttempted: Boolean,
        val autoSaveSaved: Boolean,
    ) {
        val succeeded: Boolean
            get() = databaseSaved && autoSaveAttempted && autoSaveSaved
    }

    suspend fun save(
        document: ProjectDocument,
        persistenceAllowed: Boolean,
    ): SaveResult = withContext(Dispatchers.IO) {
        if (!persistenceAllowed) {
            return@withContext SaveResult(
                databaseSaved = false,
                autoSaveAttempted = false,
                autoSaveSaved = false,
            )
        }

        transactionalWriter?.let { writer ->
            val committed = writer(document) { committedDocument -> databaseWriter(committedDocument) }
            return@withContext SaveResult(
                databaseSaved = committed.databaseSaved,
                autoSaveAttempted = true,
                autoSaveSaved = committed.autoSaveSaved,
            )
        }

        saveDatabase(document)
        SaveResult(
            databaseSaved = true,
            autoSaveAttempted = true,
            autoSaveSaved = autoSaveWriter(document),
        )
    }

    suspend fun saveDatabase(document: ProjectDocument) = withContext(Dispatchers.IO) {
        databaseWriter(document)
    }
}
