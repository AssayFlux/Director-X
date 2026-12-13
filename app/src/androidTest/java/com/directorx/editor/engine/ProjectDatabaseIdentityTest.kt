package com.directorx.editor.engine

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectDatabaseIdentityTest {
    @Test
    fun legacyDatabaseIsCopiedAndRetained() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyName = "clearcut-identity-migration-test.db"
        val currentName = "directorx-identity-migration-test.db"
        context.deleteDatabase(legacyName)
        context.deleteDatabase(currentName)
        val legacy = context.getDatabasePath(legacyName)
        SQLiteDatabase.openOrCreateDatabase(legacy, null).use { database ->
            database.execSQL("CREATE TABLE migration_probe (value TEXT NOT NULL)")
            database.execSQL("INSERT INTO migration_probe(value) VALUES ('preserved')")
        }

        assertEquals(currentName, ProjectDatabaseIdentity.resolve(context, currentName, legacyName))
        assertTrue("Legacy recovery copy must remain available", legacy.isFile)
        val migrated = context.getDatabasePath(currentName)
        SQLiteDatabase.openDatabase(migrated.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery("SELECT value FROM migration_probe", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("preserved", cursor.getString(0))
            }
        }
        context.deleteDatabase(legacyName)
        context.deleteDatabase(currentName)
    }
    @Test
    fun invalidLegacyDatabaseFallsBackWithoutDeletingOriginal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyName = "clearcut-invalid-migration-test.db"
        val currentName = "directorx-invalid-migration-test.db"
        context.deleteDatabase(legacyName)
        context.deleteDatabase(currentName)
        val legacy = context.getDatabasePath(legacyName)
        legacy.writeText("not a sqlite database")

        assertEquals(legacyName, ProjectDatabaseIdentity.resolve(context, currentName, legacyName))
        assertTrue("Invalid legacy data must remain available for recovery", legacy.isFile)
        assertEquals("not a sqlite database", legacy.readText())

        context.deleteDatabase(legacyName)
        context.deleteDatabase(currentName)
    }

}
