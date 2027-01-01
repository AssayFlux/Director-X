package com.directorx.editor.engine

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.directorx.editor.model.AspectRatio
import com.directorx.editor.model.ProxyResolution
import com.directorx.editor.model.Resolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun corruptPreferencesFile_replacedWithDefaultsAndAllowsWrites() = runBlocking {
        val settingsFile = temp.newFile("clearcut_settings.preferences_pb")
        settingsFile.writeBytes(byteArrayOf(0x7f, 0x45, 0x4c, 0x46, 0x00))
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("settings-reset-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { settingsFile },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repo = SettingsRepository(dataStore, reportStore)

            assertEquals(AppSettings(), repo.settings.first())
            repo.updateFrameRate(60)
            assertEquals(60, repo.settings.first().defaultFrameRate)

            val report = reportStore.latestReport()
            assertNotNull(report)
            assertEquals(SettingsResetReportStore.DEFAULT_REASON, report!!.reason)
            assertNotNull(reportStore.buildDiagnosticText())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun legacySettingsMigrationCopiesWithoutDeletingOriginalOrOverwritingNewerFile() {
        val legacy = temp.newFile("clearcut_settings.preferences_pb").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val current = temp.root.resolve("directorx_settings.preferences_pb")
        migrateLegacySettingsFile(legacy, current)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), current.readBytes())
        assertTrue("Legacy settings must remain as a recovery copy", legacy.isFile)
        current.writeBytes(byteArrayOf(9))
        migrateLegacySettingsFile(legacy, current)
        assertArrayEquals(byteArrayOf(9), current.readBytes())
    }


    @Test
    fun failedSettingsMigrationFallsBackToRetainedLegacyFile() {
        val legacy = temp.newFile("clearcut_settings_fallback.preferences_pb")
            .apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val blockedParent = temp.newFile("not-a-directory")
        val current = java.io.File(blockedParent, "directorx_settings.preferences_pb")

        assertEquals(legacy, resolveSettingsDataStoreFile(legacy, current))
        assertArrayEquals(byteArrayOf(7, 8, 9), legacy.readBytes())
        assertTrue("A failed migration must not create a replacement store", !current.exists())
    }

    @Test
    fun mapPreferencesToAppSettings_defaultsInvalidKeysWithoutFullWipe() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.RESOLUTION to "NOT_A_RESOLUTION",
            SettingsPreferenceKeys.FRAME_RATE to 999,
            SettingsPreferenceKeys.ASPECT_RATIO to "BROKEN_RATIO",
            SettingsPreferenceKeys.PROXY_RES to "MISSING_PROXY_SIZE",
            SettingsPreferenceKeys.DEFAULT_TRACK_HEIGHT to 2,
            SettingsPreferenceKeys.THUMBNAIL_CACHE_SIZE_MB to 9999,
            SettingsPreferenceKeys.DEFAULT_CODEC to "FAKE_CODEC",
            SettingsPreferenceKeys.DEFAULT_EXPORT_QUALITY to "FAKE_QUALITY",
            SettingsPreferenceKeys.DESKTOP_OVERRIDE to "MAYBE",
            SettingsPreferenceKeys.APPEARANCE_MODE to "LIGHTISH",
            SettingsPreferenceKeys.PROXY_ENABLED to false,
            SettingsPreferenceKeys.AUTO_SAVE to false,
            SettingsPreferenceKeys.ACOUSTID_KEY to "kept-local-key",
        )

        val settings = mapPreferencesToAppSettings(prefs)

        assertEquals(Resolution.FHD_1080P, settings.defaultResolution)
        assertEquals(30, settings.defaultFrameRate)
        assertEquals(AspectRatio.RATIO_16_9, settings.defaultAspectRatio)
        assertEquals(ProxyResolution.QUARTER, settings.proxyResolution)
        assertEquals(64, settings.defaultTrackHeight)
        assertNull(settings.thumbnailCacheSizeMb)
        assertEquals("H264", settings.defaultCodec)
        assertEquals("HIGH", settings.defaultExportQuality)
        assertEquals(DesktopOverride.AUTO, settings.desktopModeOverride)
        assertEquals(AppearanceMode.PRIMARY_BRAND, settings.appearanceMode)
        assertEquals(false, settings.proxyEnabled)
        assertEquals(false, settings.autoSaveEnabled)
        assertEquals("kept-local-key", settings.acoustIdApiKey)
        assertEquals(false, settings.optionalAiModelDownloadsEnabled)
    }

    @Test
    fun highContrastAppearancePreferencesRoundTripWithoutCollapsingVariants() {
        listOf(
            AppearanceMode.HIGH_CONTRAST,
            AppearanceMode.HIGH_CONTRAST_DARK,
        ).forEach { mode ->
            val prefs = mutablePreferencesOf(
                SettingsPreferenceKeys.APPEARANCE_MODE to mode.name,
            )
            assertEquals(mode, mapPreferencesToAppSettings(prefs).appearanceMode)
        }
        val legacyPrefs = mutablePreferencesOf(
            SettingsPreferenceKeys.APPEARANCE_MODE to AppearanceMode.DARK.name,
        )
        assertEquals(
            AppearanceMode.PRIMARY_BRAND,
            mapPreferencesToAppSettings(legacyPrefs).appearanceMode,
        )
    }

    @Test
    fun validUpdatesSurviveRecoveredStore() = runBlocking {
        val settingsFile = temp.root.resolve("clearcut_settings_valid.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("settings-reset-valid.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { settingsFile },
                resetReportStore = reportStore,
                scope = scope,
            )
            dataStore.edit {
                it[SettingsPreferenceKeys.FRAME_RATE] = 24
                it[SettingsPreferenceKeys.PROXY_ENABLED] = false
                it[SettingsPreferenceKeys.THUMBNAIL_CACHE_SIZE_MB] = 256
                it[SettingsPreferenceKeys.OPTIONAL_AI_MODEL_DOWNLOADS_ENABLED] = true
            }
            val repo = SettingsRepository(dataStore, reportStore)

            val settings = repo.settings.first()
            assertEquals(24, settings.defaultFrameRate)
            assertEquals(false, settings.proxyEnabled)
            assertEquals(256, settings.thumbnailCacheSizeMb)
            assertEquals(true, settings.optionalAiModelDownloadsEnabled)
            assertEquals(null, reportStore.latestReport())
        } finally {
            scope.cancel()
        }
    }
}
