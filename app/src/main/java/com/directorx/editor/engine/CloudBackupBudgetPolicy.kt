package com.directorx.editor.engine

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Measures the complete legacy/cloud Auto Backup include scope. Android's
 * per-app quota is 25 MB; the app targets 20 MB to leave headroom for backup
 * metadata and platform accounting.
 *
 * This policy is applied before autosave and stabilization-profile promotion.
 * Database growth is measured as part of every projection; if the database alone
 * exceeds the safe budget, new recovery writes fail closed and preserve the
 * previous valid autosave/profile rather than silently expanding the backup set.
 */
internal object CloudBackupBudgetPolicy {
    const val ANDROID_QUOTA_BYTES = 25_000_000L
    const val SAFE_BUDGET_BYTES = 20_000_000L

    data class Snapshot(
        val databaseBytes: Long,
        val autoSaveBytes: Long,
        val stabilizationProfileBytes: Long,
    ) {
        val totalBytes: Long
            get() = databaseBytes + autoSaveBytes + stabilizationProfileBytes
        val remainingSafeBytes: Long
            get() = (SAFE_BUDGET_BYTES - totalBytes).coerceAtLeast(0L)
        val withinSafeBudget: Boolean
            get() = totalBytes <= SAFE_BUDGET_BYTES
    }

    fun measure(context: Context): Snapshot {
        val databaseDirectory = context.getDatabasePath(
            ProjectDatabaseIdentity.CURRENT_DATABASE_NAME
        ).parentFile
        return measure(
            databaseDirectory = databaseDirectory,
            autoSaveDirectory = File(context.filesDir, "autosave"),
            stabilizationProfileDirectory = File(context.filesDir, "stabilization_profiles"),
        )
    }

    internal fun measure(
        databaseDirectory: File?,
        autoSaveDirectory: File,
        stabilizationProfileDirectory: File,
    ): Snapshot = Snapshot(
        databaseBytes = sumIncludedFiles(databaseDirectory),
        autoSaveBytes = sumIncludedFiles(autoSaveDirectory) { !it.name.endsWith(".tmp") },
        stabilizationProfileBytes = sumIncludedFiles(stabilizationProfileDirectory) { !it.name.endsWith(".tmp") },
    )

    fun projectedBytesAfterReplacement(
        snapshot: Snapshot,
        replacedFiles: Collection<File>,
        replacementBytes: Long,
    ): Long {
        require(replacementBytes >= 0L)
        val replacedBytes = replacedFiles.sumOf { file ->
            if (file.isFile && !(file.parentFile?.name == "autosave" && file.name.endsWith(".tmp"))) {
                file.length()
            } else {
                0L
            }
        }
        return (snapshot.totalBytes - replacedBytes).coerceAtLeast(0L) + replacementBytes
    }

    fun requireWithinSafeBudget(projectedBytes: Long, snapshot: Snapshot) {
        if (projectedBytes > SAFE_BUDGET_BYTES) {
            throw IOException(
                "Cloud backup payload would be $projectedBytes bytes " +
                    "(database=${snapshot.databaseBytes}, autosave=${snapshot.autoSaveBytes}, " +
                    "stabilizationProfiles=${snapshot.stabilizationProfileBytes}); " +
                    "safe budget is $SAFE_BUDGET_BYTES bytes and Android quota is $ANDROID_QUOTA_BYTES bytes"
            )
        }
    }

    private fun sumIncludedFiles(
        root: File?,
        include: (File) -> Boolean = { true },
    ): Long {
        if (root == null || !root.exists()) return 0L
        if (root.isFile) return if (include(root)) root.length() else 0L
        return root.walkTopDown()
            .filter { it.isFile && include(it) }
            .sumOf { it.length() }
    }
}
