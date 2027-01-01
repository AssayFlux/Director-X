package com.directorx.editor.engine

import android.content.Context
import com.directorx.editor.engine.AppLog
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStoreFile
import com.directorx.editor.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private const val SETTINGS_DATASTORE_NAME = "directorx_settings"
private const val LEGACY_SETTINGS_DATASTORE_NAME = "clearcut_settings"
private const val APPEARANCE_BOOTSTRAP_PREFS = "directorx_appearance_bootstrap"
private const val LEGACY_APPEARANCE_BOOTSTRAP_PREFS = "clearcut_appearance_bootstrap"
private const val APPEARANCE_BOOTSTRAP_KEY = "appearance_mode"

data class AppSettings(
    val defaultResolution: Resolution = Resolution.FHD_1080P,
    val defaultFrameRate: Int = 30,
    val defaultAspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
    val defaultCodec: String = "H264",
    val proxyEnabled: Boolean = true,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 60,
    val proxyResolution: ProxyResolution = ProxyResolution.QUARTER,
    val editorMode: String = "Pro",
    val hapticEnabled: Boolean = true,
    val showWaveforms: Boolean = true,
    val defaultTrackHeight: Int = 64,
    val snapToBeat: Boolean = false,
    val snapToMarker: Boolean = true,
    /** Null means the cache follows the automatic heap/8 policy. */
    val thumbnailCacheSizeMb: Int? = null,
    val defaultExportQuality: String = "HIGH",
    val aiModelWifiOnly: Boolean = true,
    /** Optional model downloads are explicitly opt-in; bundled models remain available. */
    val optionalAiModelDownloadsEnabled: Boolean = false,
    // v3.69: UI-mode flags. `desktopMode` is auto-detected from the device
    // config (Samsung DeX, Chromebook, or generic large-screen + mouse). It
    // can still be user-overridden via [updateDesktopModeOverride]. `oneHandedMode`
    // is strictly user-opt-in and intended for phone-width sessions.
    val oneHandedMode: Boolean = false,
    val desktopModeOverride: DesktopOverride = DesktopOverride.AUTO,
    // v3.69: optional AcoustID API key for content-ID lookup. Empty = use the
    // local hash-only path (see ContentIdEngine).
    val acoustIdApiKey: String = "",
    val includeDiagnosticTimelineShape: Boolean = false,
    /**
     * Include the raw encoder error text in a shared diagnostics bundle. Off by
     * default: a codec error can quote a filename, a caption, or a path, and generic
     * redaction cannot recognise arbitrary user text. With only the error class, though,
     * a triager often cannot tell two different failures apart -- so this is the user's
     * call to make, explicitly.
     */
    val includeDiagnosticRawErrorText: Boolean = false,
    val includeDiagnosticHeapDump: Boolean = false,
    val appearanceMode: AppearanceMode = AppearanceMode.PRIMARY_BRAND,
    /** Complete UI-only customization snapshot; defaults preserve the current interface. */
    val uiCustomization: UiCustomization = UiCustomization(),
    // Opt-in passive update check for sideload / GitHub-release installs. Off by
    // default so no network request is ever made without explicit consent.
    val updateCheckEnabled: Boolean = false,
    // Versioned explicit consent for MediaPipe on-device Tasks (selfie
    // segmentation, face detection). 0 = no consent. The MediaPipe Tasks SDK
    // uploads anonymous performance metrics to Google via Play Services
    // DataTransport, so no ImageSegmenter/FaceDetector may be constructed until
    // the stored version is at least MediaPipeUsageGate.CONSENT_VERSION. Bumping
    // the gate's CONSENT_VERSION forces re-consent after a material disclosure
    // change. Off by default; all non-MediaPipe editing works without it.
    val mediaPipeConsentVersion: Int = 0,
    /** Portrait is the default; landscape requires explicit user opt-in. */
    val allowLandscapeMode: Boolean = false,
)

enum class DesktopOverride { AUTO, FORCE_ON, FORCE_OFF }

/**
 * Appearance preference values retained for storage compatibility.
 *
 * The legacy DARK identifier remains readable for persisted-preference compatibility and
 * resolves to the primary brand. HIGH_CONTRAST and HIGH_CONTRAST_DARK are selectable
 * light and dark high-contrast appearances. There is no "System" entry because that
 * setting previously behaved as a no-op.
 */
enum class AppearanceMode {
    PRIMARY_BRAND,
    MIDNIGHT_CINEMA,
    FOREST_ATELIER,
    BURGUNDY_EDITORIAL,
    OCEAN_STUDIO,
    GRAPHITE_LUXE,
    SANDSTONE,
    LAVENDER_FILM,
    COPPER_STUDIO,
    ARCTIC_MINIMAL,
    HIGH_CONTRAST,
    DARK, // Retained only to migrate old persisted preferences.
    HIGH_CONTRAST_DARK,
}

internal object SettingsPreferenceKeys {
    val RESOLUTION = stringPreferencesKey("default_resolution")
    val FRAME_RATE = intPreferencesKey("default_frame_rate")
    val ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
    val AUTO_SAVE = booleanPreferencesKey("auto_save_enabled")
    val AUTO_SAVE_INTERVAL = intPreferencesKey("auto_save_interval_sec")
    val PROXY_RES = stringPreferencesKey("proxy_resolution")
    val DEFAULT_CODEC = stringPreferencesKey("default_codec")
    val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
    val FAVORITE_EFFECTS = stringSetPreferencesKey("favorite_effects")
    val RECENT_EFFECTS = stringPreferencesKey("recent_effects")
    val EDITOR_MODE = stringPreferencesKey("editor_mode")
    val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
    val SHOW_WAVEFORMS = booleanPreferencesKey("show_waveforms")
    val DEFAULT_TRACK_HEIGHT = intPreferencesKey("default_track_height")
    val SNAP_TO_BEAT = booleanPreferencesKey("snap_to_beat")
    val SNAP_TO_MARKER = booleanPreferencesKey("snap_to_marker")
    val THUMBNAIL_CACHE_SIZE_MB = intPreferencesKey("thumbnail_cache_size_mb")
    val DEFAULT_EXPORT_QUALITY = stringPreferencesKey("default_export_quality")
    val AI_MODEL_WIFI_ONLY = booleanPreferencesKey("ai_model_wifi_only")
    val OPTIONAL_AI_MODEL_DOWNLOADS_ENABLED = booleanPreferencesKey("optional_ai_model_downloads_enabled")
    val ONE_HANDED_MODE = booleanPreferencesKey("one_handed_mode")
    val DESKTOP_OVERRIDE = stringPreferencesKey("desktop_override")
    val ACOUSTID_KEY = stringPreferencesKey("acoustid_api_key")
    val INCLUDE_DIAGNOSTIC_TIMELINE_SHAPE = booleanPreferencesKey("include_diagnostic_timeline_shape")
    val INCLUDE_DIAGNOSTIC_RAW_ERROR_TEXT = booleanPreferencesKey("include_diagnostic_raw_error_text")
    val INCLUDE_DIAGNOSTIC_HEAP_DUMP = booleanPreferencesKey("include_diagnostic_heap_dump")
    val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")

    val CUSTOMIZATION_PRESET = stringPreferencesKey("ui_customization_preset")
    val CUSTOMIZATION_OVERALL_SCALE = intPreferencesKey("ui_customization_overall_scale")
    val CUSTOMIZATION_TEXT_SCALE = intPreferencesKey("ui_customization_text_scale")
    val CUSTOMIZATION_BUTTON_SCALE = intPreferencesKey("ui_customization_button_scale")
    val CUSTOMIZATION_ICON_SCALE = intPreferencesKey("ui_customization_icon_scale")
    val CUSTOMIZATION_SPACING_SCALE = intPreferencesKey("ui_customization_spacing_scale")
    val CUSTOMIZATION_CARD_PADDING_SCALE = intPreferencesKey("ui_customization_card_padding_scale")
    val CUSTOMIZATION_TOOLBAR_SCALE = intPreferencesKey("ui_customization_toolbar_scale")
    val CUSTOMIZATION_BUTTON_RADIUS = intPreferencesKey("ui_customization_button_radius")
    val CUSTOMIZATION_ICON_BUTTON_RADIUS = intPreferencesKey("ui_customization_icon_button_radius")
    val CUSTOMIZATION_CARD_RADIUS = intPreferencesKey("ui_customization_card_radius")
    val CUSTOMIZATION_FIELD_RADIUS = intPreferencesKey("ui_customization_field_radius")
    val CUSTOMIZATION_CHIP_RADIUS = intPreferencesKey("ui_customization_chip_radius")
    val CUSTOMIZATION_DIALOG_RADIUS = intPreferencesKey("ui_customization_dialog_radius")
    val CUSTOMIZATION_BOTTOM_SHEET_RADIUS = intPreferencesKey("ui_customization_bottom_sheet_radius")
    val CUSTOMIZATION_NAVIGATION_RADIUS = intPreferencesKey("ui_customization_navigation_radius")
    val CUSTOMIZATION_EDITOR_PANEL_RADIUS = intPreferencesKey("ui_customization_editor_panel_radius")
    val CUSTOMIZATION_FONT_FAMILY = stringPreferencesKey("ui_customization_font_family")
    val CUSTOMIZATION_FONT_WEIGHT = stringPreferencesKey("ui_customization_font_weight")
    val CUSTOMIZATION_LETTER_SPACING = intPreferencesKey("ui_customization_letter_spacing")
    val CUSTOMIZATION_LINE_HEIGHT = intPreferencesKey("ui_customization_line_height")
    val CUSTOMIZATION_MOTION_INTENSITY = intPreferencesKey("ui_customization_motion_intensity")
    val CUSTOMIZATION_TRANSITION_DURATION = intPreferencesKey("ui_customization_transition_duration")
    val CUSTOMIZATION_HEADING_SCALE = intPreferencesKey("ui_customization_heading_scale")
    val CUSTOMIZATION_BODY_SCALE = intPreferencesKey("ui_customization_body_scale")
    val CUSTOMIZATION_LABEL_SCALE = intPreferencesKey("ui_customization_label_scale")
    val CUSTOMIZATION_DENSITY = stringPreferencesKey("ui_customization_density")
    val CUSTOMIZATION_MOTION = stringPreferencesKey("ui_customization_motion")
    val CUSTOMIZATION_PRESS_FEEDBACK = stringPreferencesKey("ui_customization_press_feedback")
    val CUSTOMIZATION_SHADOW = stringPreferencesKey("ui_customization_shadow")
    val CUSTOMIZATION_ACCENT_COLOR = stringPreferencesKey("ui_customization_accent_color")
    val CUSTOMIZATION_SECONDARY_ACCENT_COLOR = stringPreferencesKey("ui_customization_secondary_accent_color")
    val CUSTOMIZATION_BACKGROUND_COLOR = stringPreferencesKey("ui_customization_background_color")
    val CUSTOMIZATION_SURFACE_COLOR = stringPreferencesKey("ui_customization_surface_color")
    val CUSTOMIZATION_CARD_COLOR = stringPreferencesKey("ui_customization_card_color")
    val CUSTOMIZATION_BORDER_COLOR = stringPreferencesKey("ui_customization_border_color")
    val CUSTOMIZATION_SELECTED_COLOR = stringPreferencesKey("ui_customization_selected_color")
    val UPDATE_CHECK_ENABLED = booleanPreferencesKey("update_check_enabled")
    val MEDIA_PIPE_CONSENT_VERSION = intPreferencesKey("mediapipe_consent_version")
    val ALLOW_LANDSCAPE_MODE = booleanPreferencesKey("allow_landscape_mode")
}

private fun parseAppearanceMode(value: String?): AppearanceMode = when (value) {
    // Preserve the two selectable high-contrast variants across process restarts.
    // DARK is the only retired appearance identifier and safely falls back to brand.
    "DARK" -> AppearanceMode.PRIMARY_BRAND
    else -> value?.enumOrNull<AppearanceMode>()
        ?.takeIf { it != AppearanceMode.DARK }
        ?: AppearanceMode.PRIMARY_BRAND
}

/** Read customization independently so corrupt/unknown keys fall back field by field. */
internal fun mapPreferencesToUiCustomization(prefs: Preferences): UiCustomization =
    UiCustomization(
        preset = prefs[SettingsPreferenceKeys.CUSTOMIZATION_PRESET]
            ?.enumOrNull<CustomizationPreset>() ?: CustomizationPreset.CLASSIC,
        overallScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_OVERALL_SCALE] ?: 100,
        textScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_TEXT_SCALE] ?: 100,
        buttonScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_SCALE] ?: 100,
        iconScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_ICON_SCALE] ?: 100,
        spacingScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_SPACING_SCALE] ?: 100,
        cardPaddingScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_CARD_PADDING_SCALE] ?: 100,
        toolbarScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_TOOLBAR_SCALE] ?: 100,
        buttonRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_RADIUS] ?: 8,
        iconButtonRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_ICON_BUTTON_RADIUS] ?: 8,
        cardRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_CARD_RADIUS] ?: 12,
        fieldRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_FIELD_RADIUS] ?: 8,
        chipRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_CHIP_RADIUS] ?: 6,
        dialogRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_DIALOG_RADIUS] ?: 12,
        bottomSheetRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BOTTOM_SHEET_RADIUS] ?: 12,
        navigationRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_NAVIGATION_RADIUS] ?: 10,
        editorPanelRadiusDp = prefs[SettingsPreferenceKeys.CUSTOMIZATION_EDITOR_PANEL_RADIUS] ?: 12,
        fontFamily = prefs[SettingsPreferenceKeys.CUSTOMIZATION_FONT_FAMILY]
            ?.enumOrNull<UiFontFamily>() ?: UiFontFamily.SYSTEM_SANS,
        fontWeight = prefs[SettingsPreferenceKeys.CUSTOMIZATION_FONT_WEIGHT]
            ?.enumOrNull<UiFontWeight>() ?: UiFontWeight.NORMAL,
        letterSpacingScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_LETTER_SPACING] ?: 100,
        lineHeightScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_LINE_HEIGHT] ?: 100,
        motionIntensityPercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_MOTION_INTENSITY] ?: 100,
        transitionDurationScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_TRANSITION_DURATION] ?: 100,
        headingScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_HEADING_SCALE] ?: 100,
        bodyScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BODY_SCALE] ?: 100,
        labelScalePercent = prefs[SettingsPreferenceKeys.CUSTOMIZATION_LABEL_SCALE] ?: 100,
        density = prefs[SettingsPreferenceKeys.CUSTOMIZATION_DENSITY]
            ?.enumOrNull<UiDensity>() ?: UiDensity.STANDARD,
        motion = prefs[SettingsPreferenceKeys.CUSTOMIZATION_MOTION]
            ?.enumOrNull<UiMotion>() ?: UiMotion.STANDARD,
        pressFeedback = prefs[SettingsPreferenceKeys.CUSTOMIZATION_PRESS_FEEDBACK]
            ?.enumOrNull<UiPressFeedback>() ?: UiPressFeedback.RIPPLE,
        shadow = prefs[SettingsPreferenceKeys.CUSTOMIZATION_SHADOW]
            ?.enumOrNull<UiShadow>() ?: UiShadow.STANDARD,
        accentColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_ACCENT_COLOR],
        secondaryAccentColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_SECONDARY_ACCENT_COLOR],
        backgroundColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BACKGROUND_COLOR],
        surfaceColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_SURFACE_COLOR],
        cardColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_CARD_COLOR],
        borderColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_BORDER_COLOR],
        selectedColorHex = prefs[SettingsPreferenceKeys.CUSTOMIZATION_SELECTED_COLOR],
    ).normalized()


private fun putOptionalColor(
    prefs: MutablePreferences,
    key: Preferences.Key<String>,
    value: String?,
) {
    if (value == null) prefs.remove(key) else prefs[key] = value
}

internal fun mapPreferencesToAppSettings(prefs: Preferences): AppSettings = AppSettings(
    defaultResolution = prefs[SettingsPreferenceKeys.RESOLUTION]?.enumOrNull<Resolution>() ?: Resolution.FHD_1080P,
    defaultFrameRate = prefs[SettingsPreferenceKeys.FRAME_RATE]?.takeIf { it in 1..120 } ?: 30,
    defaultAspectRatio = prefs[SettingsPreferenceKeys.ASPECT_RATIO]?.enumOrNull<AspectRatio>()
        ?: AspectRatio.RATIO_16_9,
    defaultCodec = prefs[SettingsPreferenceKeys.DEFAULT_CODEC]
        ?.takeIf { codec -> runCatching { VideoCodec.valueOf(codec) }.isSuccess }
        ?: VideoCodec.H264.name,
    proxyEnabled = prefs[SettingsPreferenceKeys.PROXY_ENABLED] ?: true,
    autoSaveEnabled = prefs[SettingsPreferenceKeys.AUTO_SAVE] ?: true,
    autoSaveIntervalSec = prefs[SettingsPreferenceKeys.AUTO_SAVE_INTERVAL]?.takeIf { it in 15..300 } ?: 60,
    proxyResolution = prefs[SettingsPreferenceKeys.PROXY_RES]?.enumOrNull<ProxyResolution>()
        ?: ProxyResolution.QUARTER,
    editorMode = prefs[SettingsPreferenceKeys.EDITOR_MODE]
        ?.takeIf { it == "Easy" || it == "Pro" }
        ?: "Pro",
    hapticEnabled = prefs[SettingsPreferenceKeys.HAPTIC_ENABLED] ?: true,
    showWaveforms = prefs[SettingsPreferenceKeys.SHOW_WAVEFORMS] ?: true,
    defaultTrackHeight = prefs[SettingsPreferenceKeys.DEFAULT_TRACK_HEIGHT]?.takeIf { it in 48..120 } ?: 64,
    snapToBeat = prefs[SettingsPreferenceKeys.SNAP_TO_BEAT] ?: false,
    snapToMarker = prefs[SettingsPreferenceKeys.SNAP_TO_MARKER] ?: true,
    thumbnailCacheSizeMb = prefs[SettingsPreferenceKeys.THUMBNAIL_CACHE_SIZE_MB]?.takeIf { it in 32..512 },
    defaultExportQuality = prefs[SettingsPreferenceKeys.DEFAULT_EXPORT_QUALITY]
        ?.takeIf { quality -> runCatching { ExportQuality.valueOf(quality) }.isSuccess }
        ?: ExportQuality.HIGH.name,
    aiModelWifiOnly = prefs[SettingsPreferenceKeys.AI_MODEL_WIFI_ONLY] ?: true,
    optionalAiModelDownloadsEnabled = prefs[SettingsPreferenceKeys.OPTIONAL_AI_MODEL_DOWNLOADS_ENABLED] ?: false,
    oneHandedMode = prefs[SettingsPreferenceKeys.ONE_HANDED_MODE] ?: false,
    desktopModeOverride = prefs[SettingsPreferenceKeys.DESKTOP_OVERRIDE]?.enumOrNull<DesktopOverride>()
        ?: DesktopOverride.AUTO,
    acoustIdApiKey = prefs[SettingsPreferenceKeys.ACOUSTID_KEY] ?: "",
    includeDiagnosticTimelineShape = prefs[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_TIMELINE_SHAPE] ?: false,
    includeDiagnosticRawErrorText = prefs[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_RAW_ERROR_TEXT] ?: false,
    includeDiagnosticHeapDump = prefs[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_HEAP_DUMP] ?: false,
    appearanceMode = parseAppearanceMode(prefs[SettingsPreferenceKeys.APPEARANCE_MODE]),
    uiCustomization = mapPreferencesToUiCustomization(prefs),
    updateCheckEnabled = prefs[SettingsPreferenceKeys.UPDATE_CHECK_ENABLED] ?: false,
    mediaPipeConsentVersion = prefs[SettingsPreferenceKeys.MEDIA_PIPE_CONSENT_VERSION]?.takeIf { it >= 0 } ?: 0,
    allowLandscapeMode = prefs[SettingsPreferenceKeys.ALLOW_LANDSCAPE_MODE] ?: false,
)

internal fun createDirectorXSettingsDataStore(
    context: Context,
    resetReportStore: SettingsResetReportStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
): DataStore<Preferences> = createDirectorXSettingsDataStore(
    produceFile = {
        val current = context.preferencesDataStoreFile(SETTINGS_DATASTORE_NAME)
        resolveSettingsDataStoreFile(
            legacyFile = context.preferencesDataStoreFile(LEGACY_SETTINGS_DATASTORE_NAME),
            currentFile = current,
        )
    },
    resetReportStore = resetReportStore,
    scope = scope,
)

internal fun resolveSettingsDataStoreFile(
    legacyFile: java.io.File,
    currentFile: java.io.File,
): java.io.File {
    if (currentFile.exists() || !legacyFile.isFile) return currentFile
    return runCatching {
        migrateLegacySettingsFile(legacyFile, currentFile)
        currentFile
    }.getOrElse { error ->
        AppLog.e("SettingsRepository", "Settings migration failed; using retained legacy settings", error)
        legacyFile
    }
}

internal fun migrateLegacySettingsFile(legacyFile: java.io.File, currentFile: java.io.File) {
    if (currentFile.exists() || !legacyFile.isFile) return
    val parent = currentFile.parentFile ?: throw IOException("Director X settings directory is unavailable")
    if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) {
        throw IOException("Could not create Director X settings directory")
    }
    val temporary = java.io.File(parent, currentFile.name + ".migrating")
    try {
        legacyFile.inputStream().use { input ->
            java.io.FileOutputStream(temporary).use { output -> input.copyTo(output); output.fd.sync() }
        }
        if (!temporary.renameTo(currentFile) && !currentFile.exists()) {
            throw IOException("Could not publish migrated Director X settings")
        }
    } catch (error: Exception) {
        temporary.delete()
        throw IOException("Could not migrate existing ClearCut settings; original data was retained", error)
    }
}

internal fun createDirectorXSettingsDataStore(
    produceFile: () -> java.io.File,
    resetReportStore: SettingsResetReportStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler {
            resetReportStore.recordCorruptionReset(it)
            runCatching { produceFile().delete() }.onFailure { deleteError ->
                AppLog.w("SettingsRepository", "Could not remove corrupt settings file before reset", deleteError)
            }
            emptyPreferences()
        },
        scope = scope,
        produceFile = produceFile,
    )

private inline fun <reified T : Enum<T>> String.enumOrNull(): T? =
    runCatching { enumValueOf<T>(this) }.getOrNull()

@Singleton
class SettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val resetReportStore: SettingsResetReportStore,
    private val applicationContext: Context? = null,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        resetReportStore: SettingsResetReportStore,
    ) : this(
        dataStore = createDirectorXSettingsDataStore(context, resetReportStore),
        resetReportStore = resetReportStore,
        applicationContext = context.applicationContext,
    )

    private val data: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    val settings: Flow<AppSettings> = data
        .map(::mapPreferencesToAppSettings)

    /**
     * A tiny synchronous mirror used only to choose the first Compose appearance.
     * DataStore remains the source of truth; the mirror is refreshed from its first
     * emission and whenever the user changes appearance.
     */
    fun cachedAppearanceMode(): AppearanceMode {
        val currentPreferences = applicationContext
            ?.getSharedPreferences(APPEARANCE_BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
        val currentValue = currentPreferences?.getString(APPEARANCE_BOOTSTRAP_KEY, null)
        if (currentValue != null) return parseAppearanceMode(currentValue)

        val legacyValue = applicationContext
            ?.getSharedPreferences(LEGACY_APPEARANCE_BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            ?.getString(APPEARANCE_BOOTSTRAP_KEY, null)
        if (legacyValue != null) {
            // Copy synchronously so the first composed frame keeps the user's selected theme.
            currentPreferences?.edit()?.putString(APPEARANCE_BOOTSTRAP_KEY, legacyValue)?.commit()
        }
        return parseAppearanceMode(legacyValue)
    }

    fun cacheAppearanceMode(value: AppearanceMode) {
        applicationContext
            ?.getSharedPreferences(APPEARANCE_BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(APPEARANCE_BOOTSTRAP_KEY, value.name)
            ?.apply()
    }

    suspend fun updateResolution(value: Resolution) {
        dataStore.edit { it[SettingsPreferenceKeys.RESOLUTION] = value.name }
    }

    suspend fun updateFrameRate(value: Int) {
        val validated = value.coerceIn(1, 120)
        dataStore.edit { it[SettingsPreferenceKeys.FRAME_RATE] = validated }
    }

    suspend fun updateAspectRatio(value: AspectRatio) {
        dataStore.edit { it[SettingsPreferenceKeys.ASPECT_RATIO] = value.name }
    }

    suspend fun updateAutoSave(enabled: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.AUTO_SAVE] = enabled }
    }

    suspend fun updateAutoSaveInterval(sec: Int) {
        dataStore.edit { it[SettingsPreferenceKeys.AUTO_SAVE_INTERVAL] = sec.coerceIn(15, 300) }
    }

    suspend fun updateProxyResolution(value: ProxyResolution) {
        dataStore.edit { it[SettingsPreferenceKeys.PROXY_RES] = value.name }
    }

    suspend fun updateDefaultCodec(value: String) {
        // Validate against known enum values to prevent storing garbage from corrupt settings
        val validated = try {
            VideoCodec.valueOf(value).name
        } catch (_: IllegalArgumentException) {
            AppLog.w("SettingsRepository", "Ignoring unknown codec value: $value")
            return
        }
        dataStore.edit { it[SettingsPreferenceKeys.DEFAULT_CODEC] = validated }
    }

    suspend fun updateProxyEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.PROXY_ENABLED] = enabled }
    }

    suspend fun getFavoriteEffects(): Set<String> {
        return data.map { it[SettingsPreferenceKeys.FAVORITE_EFFECTS] ?: emptySet() }.first()
    }

    suspend fun toggleFavoriteEffect(effectType: String) {
        dataStore.edit { prefs ->
            val current = prefs[SettingsPreferenceKeys.FAVORITE_EFFECTS] ?: emptySet()
            prefs[SettingsPreferenceKeys.FAVORITE_EFFECTS] = if (effectType in current) {
                current - effectType
            } else {
                current + effectType
            }
        }
    }

    suspend fun addRecentEffect(effectType: String) {
        dataStore.edit { prefs ->
            val current = (prefs[SettingsPreferenceKeys.RECENT_EFFECTS] ?: "")
                .split(",")
                .filter { it.isNotBlank() && it != effectType }
            val updated = (listOf(effectType) + current).take(20)
            prefs[SettingsPreferenceKeys.RECENT_EFFECTS] = updated.joinToString(",")
        }
    }

    suspend fun updateEditorMode(mode: String) {
        val normalized = when (mode) {
            "Easy", "Pro" -> mode
            else -> return
        }
        dataStore.edit { it[SettingsPreferenceKeys.EDITOR_MODE] = normalized }
    }

    suspend fun updateHapticEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun getRecentEffects(): List<String> {
        return data.map { prefs ->
            (prefs[SettingsPreferenceKeys.RECENT_EFFECTS] ?: "")
                .split(",")
                .filter { it.isNotBlank() }
        }.first()
    }

    suspend fun updateShowWaveforms(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.SHOW_WAVEFORMS] = value }
    }

    suspend fun updateDefaultTrackHeight(value: Int) {
        dataStore.edit { it[SettingsPreferenceKeys.DEFAULT_TRACK_HEIGHT] = value.coerceIn(48, 120) }
    }

    suspend fun updateSnapToBeat(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.SNAP_TO_BEAT] = value }
    }

    suspend fun updateSnapToMarker(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.SNAP_TO_MARKER] = value }
    }

    suspend fun updateThumbnailCacheSize(value: Int) {
        dataStore.edit { it[SettingsPreferenceKeys.THUMBNAIL_CACHE_SIZE_MB] = value.coerceIn(32, 512) }
    }

    suspend fun clearThumbnailCacheSize() {
        dataStore.edit { it.remove(SettingsPreferenceKeys.THUMBNAIL_CACHE_SIZE_MB) }
    }

    suspend fun updateDefaultExportQuality(value: String) {
        val validated = try { ExportQuality.valueOf(value).name } catch (_: IllegalArgumentException) { return }
        dataStore.edit { it[SettingsPreferenceKeys.DEFAULT_EXPORT_QUALITY] = validated }
    }

    suspend fun updateAiModelWifiOnly(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.AI_MODEL_WIFI_ONLY] = value }
    }

    suspend fun updateOptionalAiModelDownloadsEnabled(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.OPTIONAL_AI_MODEL_DOWNLOADS_ENABLED] = value }
    }

    suspend fun updateIncludeDiagnosticTimelineShape(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_TIMELINE_SHAPE] = value }
    }

    suspend fun updateIncludeDiagnosticRawErrorText(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_RAW_ERROR_TEXT] = value }
    }

    suspend fun updateIncludeDiagnosticHeapDump(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.INCLUDE_DIAGNOSTIC_HEAP_DUMP] = value }
    }

    suspend fun updateAllowLandscapeMode(enabled: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.ALLOW_LANDSCAPE_MODE] = enabled }
    }

    suspend fun updateAppearanceMode(value: AppearanceMode) {
        dataStore.edit { it[SettingsPreferenceKeys.APPEARANCE_MODE] = value.name }
        cacheAppearanceMode(value)
    }

    private fun normalizedCustomizationForStorage(value: UiCustomization): UiCustomization {
        val normalized = value.normalized()
        // A control edit that no longer matches its named preset becomes Custom even
        // when a caller forgets to flip the preset selector explicitly.
        return if (
            normalized.preset != CustomizationPreset.CUSTOM &&
            normalized != UiCustomization.defaultsFor(normalized.preset).normalized()
        ) normalized.copy(preset = CustomizationPreset.CUSTOM) else normalized
    }

    private fun writeUiCustomization(prefs: MutablePreferences, safe: UiCustomization) {
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_PRESET] = safe.preset.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_OVERALL_SCALE] = safe.overallScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_TEXT_SCALE] = safe.textScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_SCALE] = safe.buttonScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_ICON_SCALE] = safe.iconScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_SPACING_SCALE] = safe.spacingScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_CARD_PADDING_SCALE] = safe.cardPaddingScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_TOOLBAR_SCALE] = safe.toolbarScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_RADIUS] = safe.buttonRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_ICON_BUTTON_RADIUS] = safe.iconButtonRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_CARD_RADIUS] = safe.cardRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_FIELD_RADIUS] = safe.fieldRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_CHIP_RADIUS] = safe.chipRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_DIALOG_RADIUS] = safe.dialogRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_BOTTOM_SHEET_RADIUS] = safe.bottomSheetRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_NAVIGATION_RADIUS] = safe.navigationRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_EDITOR_PANEL_RADIUS] = safe.editorPanelRadiusDp
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_FONT_FAMILY] = safe.fontFamily.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_FONT_WEIGHT] = safe.fontWeight.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_LETTER_SPACING] = safe.letterSpacingScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_LINE_HEIGHT] = safe.lineHeightScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_MOTION_INTENSITY] = safe.motionIntensityPercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_TRANSITION_DURATION] = safe.transitionDurationScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_HEADING_SCALE] = safe.headingScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_BODY_SCALE] = safe.bodyScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_LABEL_SCALE] = safe.labelScalePercent
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_DENSITY] = safe.density.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_MOTION] = safe.motion.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_PRESS_FEEDBACK] = safe.pressFeedback.name
            prefs[SettingsPreferenceKeys.CUSTOMIZATION_SHADOW] = safe.shadow.name
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_ACCENT_COLOR, safe.accentColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_SECONDARY_ACCENT_COLOR, safe.secondaryAccentColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_BACKGROUND_COLOR, safe.backgroundColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_SURFACE_COLOR, safe.surfaceColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_CARD_COLOR, safe.cardColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_BORDER_COLOR, safe.borderColorHex)
            putOptionalColor(prefs, SettingsPreferenceKeys.CUSTOMIZATION_SELECTED_COLOR, safe.selectedColorHex)
    }

    /** Atomically apply the theme and the complete customization snapshot. */
    suspend fun updateAppearanceSettings(mode: AppearanceMode, customization: UiCustomization) {
        val safe = normalizedCustomizationForStorage(customization)
        dataStore.edit { prefs ->
            prefs[SettingsPreferenceKeys.APPEARANCE_MODE] = mode.name
            writeUiCustomization(prefs, safe)
        }
        cacheAppearanceMode(mode)
    }

    /** Atomically persist a complete customization snapshot without changing the theme. */
    suspend fun updateUiCustomization(value: UiCustomization) {
        val safe = normalizedCustomizationForStorage(value)
        dataStore.edit { prefs -> writeUiCustomization(prefs, safe) }
    }

    suspend fun updateCustomizationPreset(preset: CustomizationPreset) {
        updateUiCustomization(UiCustomization.defaultsFor(preset))
    }

    /** Remove customization keys; the typed model then resolves to original defaults. */
    suspend fun resetUiCustomization() {
        dataStore.edit { prefs ->
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_PRESET)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_OVERALL_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_TEXT_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_ICON_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_SPACING_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_CARD_PADDING_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_TOOLBAR_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BUTTON_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_ICON_BUTTON_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_CARD_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_FIELD_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_CHIP_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_DIALOG_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BOTTOM_SHEET_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_NAVIGATION_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_EDITOR_PANEL_RADIUS)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_FONT_FAMILY)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_FONT_WEIGHT)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_LETTER_SPACING)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_LINE_HEIGHT)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_MOTION_INTENSITY)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_TRANSITION_DURATION)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_HEADING_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BODY_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_LABEL_SCALE)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_DENSITY)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_MOTION)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_PRESS_FEEDBACK)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_SHADOW)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_ACCENT_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_SECONDARY_ACCENT_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BACKGROUND_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_SURFACE_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_CARD_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_BORDER_COLOR)
            prefs.remove(SettingsPreferenceKeys.CUSTOMIZATION_SELECTED_COLOR)
        }
    }

    suspend fun updateUpdateCheckEnabled(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.UPDATE_CHECK_ENABLED] = value }
    }

    suspend fun updateMediaPipeConsentVersion(value: Int) {
        dataStore.edit { it[SettingsPreferenceKeys.MEDIA_PIPE_CONSENT_VERSION] = value.coerceAtLeast(0) }
    }

    suspend fun updateOneHandedMode(value: Boolean) {
        dataStore.edit { it[SettingsPreferenceKeys.ONE_HANDED_MODE] = value }
    }

    suspend fun updateDesktopOverride(value: DesktopOverride) {
        dataStore.edit { it[SettingsPreferenceKeys.DESKTOP_OVERRIDE] = value.name }
    }

    suspend fun updateAcoustIdKey(value: String) {
        // Trim + cap to a sane length so corrupt pastes can't blow up the
        // DataStore file.
        val sanitised = value.trim().take(64)
        dataStore.edit { it[SettingsPreferenceKeys.ACOUSTID_KEY] = sanitised }
    }

    fun latestSettingsResetReport(): SettingsResetReport? =
        resetReportStore.latestReport()
}
