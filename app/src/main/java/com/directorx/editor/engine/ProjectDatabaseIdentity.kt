package com.directorx.editor.engine

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** One-time, non-destructive migration from the inherited ClearCut Room filename. */
internal object ProjectDatabaseIdentity {
    const val CURRENT_DATABASE_NAME = "directorx.db"
    const val LEGACY_DATABASE_NAME = "clearcut.db"

    @Synchronized
    fun resolve(context: Context): String =
        resolve(context, CURRENT_DATABASE_NAME, LEGACY_DATABASE_NAME)

    @Synchronized
    internal fun resolve(context: Context, currentDatabaseName: String, legacyDatabaseName: String): String {
        val current = context.getDatabasePath(currentDatabaseName)
        if (current.isFile) return currentDatabaseName
        val legacy = context.getDatabasePath(legacyDatabaseName)
        if (!legacy.isFile) return currentDatabaseName
        val parent = current.parentFile ?: throw IOException("Director X database directory is unavailable")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw IOException("Could not create Director X database directory")
        }
        val temporary = File(parent, "$currentDatabaseName.migrating")
        if (temporary.exists() && !temporary.delete()) {
            throw IOException("Could not clear an interrupted database migration")
        }
        try {
            checkpointAndVerify(legacy)
            legacy.inputStream().use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            checkpointAndVerify(temporary)
            if (current.exists()) temporary.delete()
            else if (!temporary.renameTo(current) && !current.exists()) {
                throw IOException("Could not publish migrated Director X database")
            }
            AppLog.i("ProjectDatabaseIdentity", "Migrated to $currentDatabaseName; legacy database retained")
            return currentDatabaseName
        } catch (error: Exception) {
            temporary.delete()
            AppLog.e("ProjectDatabaseIdentity", "Database migration failed; legacy database retained", error)
            throw IOException("Could not safely migrate the existing project database", error)
        }
    }

    private fun checkpointAndVerify(file: File) {
        val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                if (cursor.moveToFirst() && cursor.getInt(0) != 0) {
                    throw IOException("SQLite WAL checkpoint is busy for ${file.name}")
                }
            }
            database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (!cursor.moveToFirst() || cursor.getString(0) != "ok") {
                    throw IOException("SQLite integrity check failed for ${file.name}")
                }
            }
        } finally {
            database.close()
        }
    }
}
