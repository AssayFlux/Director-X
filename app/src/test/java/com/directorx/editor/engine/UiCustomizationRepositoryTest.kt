package com.directorx.editor.engine

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UiCustomizationRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun defaultsPreserveCurrentAppearanceAndHaveNoColorOverrides() {
        val customization = mapPreferencesToUiCustomization(mutablePreferencesOf())

        assertEquals(UiCustomization(), customization)
        assertEquals(100, customization.overallScalePercent)
        assertEquals(100, customization.textScalePercent)
        assertEquals(8, customization.buttonRadiusDp)
        assertEquals(8, customization.iconButtonRadiusDp)
        assertEquals(12, customization.cardRadiusDp)
        assertEquals(8, customization.fieldRadiusDp)
        assertEquals(6, customization.chipRadiusDp)
        assertEquals(12, customization.dialogRadiusDp)
        assertEquals(12, customization.bottomSheetRadiusDp)
        assertEquals(10, customization.navigationRadiusDp)
        assertEquals(12, customization.editorPanelRadiusDp)
        assertEquals(UiDensity.STANDARD, customization.density)
        assertNull(customization.accentColorHex)
        assertNull(customization.backgroundColorHex)
    }

    @Test
    fun normalizationClampsAllNumericFamiliesAndRejectsMalformedColors() {
        val value = UiCustomization(
            overallScalePercent = 1,
            textScalePercent = 999,
            buttonScalePercent = 1,
            iconScalePercent = 999,
            spacingScalePercent = 1,
            cardPaddingScalePercent = 999,
            toolbarScalePercent = 1,
            buttonRadiusDp = 99,
            iconButtonRadiusDp = -1,
            cardRadiusDp = 99,
            fieldRadiusDp = -1,
            chipRadiusDp = 99,
            dialogRadiusDp = -1,
            bottomSheetRadiusDp = 99,
            navigationRadiusDp = -1,
            editorPanelRadiusDp = 99,
            letterSpacingScalePercent = 1,
            lineHeightScalePercent = 999,
            motionIntensityPercent = 999,
            transitionDurationScalePercent = 1,
            headingScalePercent = 1,
            bodyScalePercent = 999,
            labelScalePercent = 1,
            accentColorHex = " #aabbcc ",
            secondaryAccentColorHex = "#abcdef",
            backgroundColorHex = "red",
            surfaceColorHex = "#12345",
            cardColorHex = "#AABBCCDD",
        ).normalized()

        assertEquals(85, value.overallScalePercent)
        assertEquals(130, value.textScalePercent)
        assertEquals(85, value.buttonScalePercent)
        assertEquals(125, value.iconScalePercent)
        assertEquals(80, value.spacingScalePercent)
        assertEquals(125, value.cardPaddingScalePercent)
        assertEquals(85, value.toolbarScalePercent)
        assertEquals(12, value.buttonRadiusDp)
        assertEquals(0, value.iconButtonRadiusDp)
        assertEquals(12, value.cardRadiusDp)
        assertEquals(0, value.fieldRadiusDp)
        assertEquals(12, value.chipRadiusDp)
        assertEquals(0, value.dialogRadiusDp)
        assertEquals(12, value.bottomSheetRadiusDp)
        assertEquals(0, value.navigationRadiusDp)
        assertEquals(12, value.editorPanelRadiusDp)
        assertEquals(75, value.letterSpacingScalePercent)
        assertEquals(150, value.lineHeightScalePercent)
        assertEquals(100, value.motionIntensityPercent)
        assertEquals(50, value.transitionDurationScalePercent)
        assertEquals(85, value.headingScalePercent)
        assertEquals(130, value.bodyScalePercent)
        assertEquals(85, value.labelScalePercent)
        assertEquals("#AABBCC", value.accentColorHex)
        assertEquals("#ABCDEF", value.secondaryAccentColorHex)
        assertNull(value.backgroundColorHex)
        assertNull(value.surfaceColorHex)
        assertEquals("#AABBCCDD", value.cardColorHex)
    }

    @Test
    fun presetDefaultsAreDeterministicAndDistinct() {
        val classic = UiCustomization.defaultsFor(CustomizationPreset.CLASSIC)
        val compact = UiCustomization.defaultsFor(CustomizationPreset.COMPACT_STUDIO)
        val comfort = UiCustomization.defaultsFor(CustomizationPreset.COMFORT_STUDIO)
        val minimal = UiCustomization.defaultsFor(CustomizationPreset.MINIMAL_GEOMETRY)
        val soft = UiCustomization.defaultsFor(CustomizationPreset.SOFT_STUDIO)

        assertEquals(classic, UiCustomization.defaultsFor(CustomizationPreset.CLASSIC))
        assertNotEquals(classic, compact)
        assertNotEquals(compact, comfort)
        assertNotEquals(minimal, soft)
        assertEquals(UiDensity.COMPACT, compact.density)
        assertEquals(UiDensity.SPACIOUS, comfort.density)
        assertEquals(UiShadow.OFF, minimal.shadow)
        assertEquals(30, minimal.motionIntensityPercent)
        assertEquals(60, minimal.transitionDurationScalePercent)
        assertEquals(UiPressFeedback.HIGHLIGHT, minimal.pressFeedback)
        assertEquals(4, minimal.cardRadiusDp)
        assertEquals(12, soft.cardRadiusDp)
        assertEquals(CustomizationPreset.CUSTOM, UiCustomization.defaultsFor(CustomizationPreset.CUSTOM).preset)
    }

    @Test
    fun malformedStoredValuesFallBackFieldByFieldWithoutDiscardingValidValues() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.CUSTOMIZATION_PRESET to "NOT_A_PRESET",
            SettingsPreferenceKeys.CUSTOMIZATION_OVERALL_SCALE to 999,
            SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_RADIUS to -10,
            SettingsPreferenceKeys.CUSTOMIZATION_FONT_FAMILY to "UNKNOWN_FONT",
            SettingsPreferenceKeys.CUSTOMIZATION_DENSITY to "ULTRA_DENSE",
            SettingsPreferenceKeys.CUSTOMIZATION_MOTION to "UNKNOWN",
            SettingsPreferenceKeys.CUSTOMIZATION_PRESS_FEEDBACK to "UNKNOWN",
            SettingsPreferenceKeys.CUSTOMIZATION_ACCENT_COLOR to "not-a-color",
            SettingsPreferenceKeys.CUSTOMIZATION_CARD_COLOR to "#112233",
        )

        val value = mapPreferencesToUiCustomization(prefs)

        assertEquals(CustomizationPreset.CLASSIC, value.preset)
        assertEquals(125, value.overallScalePercent)
        assertEquals(0, value.buttonRadiusDp)
        assertEquals(UiFontFamily.SYSTEM_SANS, value.fontFamily)
        assertEquals(UiDensity.STANDARD, value.density)
        assertEquals(UiMotion.STANDARD, value.motion)
        assertEquals(UiPressFeedback.RIPPLE, value.pressFeedback)
        assertNull(value.accentColorHex)
        assertEquals("#112233", value.cardColorHex)
    }

    @Test
    fun repositoryRoundTripsCompleteCustomizationSnapshot() = runBlocking {
        val file = temp.root.resolve("directorx-customization-roundtrip.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("customization-roundtrip-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repository = SettingsRepository(dataStore, reportStore)
            val expected = UiCustomization(
                preset = CustomizationPreset.CUSTOM,
                overallScalePercent = 112,
                textScalePercent = 118,
                buttonScalePercent = 108,
                iconScalePercent = 115,
                spacingScalePercent = 92,
                cardPaddingScalePercent = 105,
                toolbarScalePercent = 110,
                buttonRadiusDp = 3,
                iconButtonRadiusDp = 5,
                cardRadiusDp = 9,
                fieldRadiusDp = 7,
                chipRadiusDp = 8,
                dialogRadiusDp = 11,
                bottomSheetRadiusDp = 12,
                navigationRadiusDp = 6,
                editorPanelRadiusDp = 10,
                fontFamily = UiFontFamily.ROUNDED,
                fontWeight = UiFontWeight.SEMIBOLD,
                letterSpacingScalePercent = 108,
                lineHeightScalePercent = 115,
                motionIntensityPercent = 72,
                transitionDurationScalePercent = 135,
                headingScalePercent = 120,
                bodyScalePercent = 110,
                labelScalePercent = 95,
                density = UiDensity.SPACIOUS,
                motion = UiMotion.REDUCED,
                pressFeedback = UiPressFeedback.HIGHLIGHT,
                shadow = UiShadow.SUBTLE,
                accentColorHex = "#123456",
                secondaryAccentColorHex = "#654321",
                backgroundColorHex = "#101112",
                surfaceColorHex = "#202122",
                cardColorHex = "#303132",
                borderColorHex = "#404142",
                selectedColorHex = "#506070",
            )

            repository.updateUiCustomization(expected)

            assertEquals(expected, repository.settings.first().uiCustomization)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun applyAppearanceSettingsPersistsThemeAndCustomizationTogether() = runBlocking {
        val file = temp.root.resolve("directorx-appearance-atomic.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("appearance-atomic-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repository = SettingsRepository(dataStore, reportStore)
            val customization = UiCustomization.defaultsFor(CustomizationPreset.COMPACT_STUDIO)
                .copy(accentColorHex = "#123456")

            repository.updateAppearanceSettings(AppearanceMode.OCEAN_STUDIO, customization)

            val applied = repository.settings.first()
            assertEquals(AppearanceMode.OCEAN_STUDIO, applied.appearanceMode)
            assertEquals(customization.copy(preset = CustomizationPreset.CUSTOM), applied.uiCustomization)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun presetUpdateAndResetDoNotChangeSelectedThemeOrOtherPreferences() = runBlocking {
        val file = temp.root.resolve("directorx-customization-reset.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("customization-reset-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repository = SettingsRepository(dataStore, reportStore)
            repository.updateAppearanceMode(AppearanceMode.OCEAN_STUDIO)
            repository.updateFrameRate(48)
            repository.updateCustomizationPreset(CustomizationPreset.COMPACT_STUDIO)

            val presetSettings = repository.settings.first()
            assertEquals(CustomizationPreset.COMPACT_STUDIO, presetSettings.uiCustomization.preset)
            assertEquals(UiDensity.COMPACT, presetSettings.uiCustomization.density)
            assertEquals(AppearanceMode.OCEAN_STUDIO, presetSettings.appearanceMode)

            repository.resetUiCustomization()
            val resetSettings = repository.settings.first()
            assertEquals(UiCustomization(), resetSettings.uiCustomization)
            assertEquals(AppearanceMode.OCEAN_STUDIO, resetSettings.appearanceMode)
            assertEquals(48, resetSettings.defaultFrameRate)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun editingPresetValuesAutomaticallyChangesPresetToCustom() = runBlocking {
        val file = temp.root.resolve("directorx-customization-edit-preset.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("customization-edit-preset-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repository = SettingsRepository(dataStore, reportStore)
            repository.updateCustomizationPreset(CustomizationPreset.COMPACT_STUDIO)
            val compact = repository.settings.first().uiCustomization
            repository.updateUiCustomization(compact.copy(buttonRadiusDp = 11))

            assertEquals(CustomizationPreset.CUSTOM, repository.settings.first().uiCustomization.preset)
            assertEquals(11, repository.settings.first().uiCustomization.buttonRadiusDp)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun customizationSnapshotSurvivesDataStoreRecreation() = runBlocking {
        val file = temp.root.resolve("directorx-customization-restart.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("customization-restart-report.jsonl"))
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val expected = UiCustomization(
            preset = CustomizationPreset.CUSTOM,
            overallScalePercent = 117,
            buttonRadiusDp = 2,
            fontFamily = UiFontFamily.MONOSPACE,
            density = UiDensity.COMPACT,
            motion = UiMotion.NONE,
            shadow = UiShadow.STRONG,
            accentColorHex = "#ABCDEF",
        )
        try {
            val firstStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = firstScope,
            )
            SettingsRepository(firstStore, reportStore).updateUiCustomization(expected)
        } finally {
            firstScope.coroutineContext[Job]?.cancelAndJoin()
        }

        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val secondStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = secondScope,
            )
            val restored = SettingsRepository(secondStore, reportStore).settings.first().uiCustomization
            assertEquals(expected, restored)
        } finally {
            secondScope.cancel()
        }
    }

    @Test
    fun updateClampsValuesBeforePersistingAndLeavesThemePreferenceUntouched() = runBlocking {
        val file = temp.root.resolve("directorx-customization-clamp.preferences_pb")
        val reportStore = SettingsResetReportStore.forFile(temp.newFile("customization-clamp-report.jsonl"))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = createDirectorXSettingsDataStore(
                produceFile = { file },
                resetReportStore = reportStore,
                scope = scope,
            )
            val repository = SettingsRepository(dataStore, reportStore)
            repository.updateAppearanceMode(AppearanceMode.BURGUNDY_EDITORIAL)
            repository.updateUiCustomization(
                UiCustomization(
                    preset = CustomizationPreset.CUSTOM,
                    overallScalePercent = 1000,
                    cardRadiusDp = 80,
                    accentColorHex = "green",
                )
            )

            val settings = repository.settings.first()
            assertEquals(125, settings.uiCustomization.overallScalePercent)
            assertEquals(12, settings.uiCustomization.cardRadiusDp)
            assertNull(settings.uiCustomization.accentColorHex)
            assertEquals(AppearanceMode.BURGUNDY_EDITORIAL, settings.appearanceMode)
        } finally {
            scope.cancel()
        }
    }
}
