package com.directorx.editor.ui.settings

import android.app.Activity
import android.app.ActivityManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import com.directorx.editor.AppLanguagePreferences
import com.directorx.editor.BuildConfig
import com.directorx.editor.R
import com.directorx.editor.engine.AppearanceMode
import com.directorx.editor.engine.CustomizationPreset
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.engine.EncoderCapabilityProbe
import com.directorx.editor.engine.AppSettings
import com.directorx.editor.engine.PrivacyDashboard
import com.directorx.editor.engine.ThumbnailCachePolicy
import com.directorx.editor.engine.segmentation.SegmentationModelState
import com.directorx.editor.engine.whisper.WhisperModelState
import com.directorx.editor.model.*
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.ui.theme.DirectorXChromeIconButton
import com.directorx.editor.ui.theme.DirectorXDialogIcon
import com.directorx.editor.ui.theme.DirectorXFilterChip
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.LocalUiCustomization
import com.directorx.editor.ui.theme.customizationShadowElevation
import com.directorx.editor.ui.theme.DirectorXMetricPill
import com.directorx.editor.ui.theme.DirectorXPrimaryButton
import com.directorx.editor.ui.theme.DirectorXScreenBackground
import com.directorx.editor.ui.theme.DirectorXSecondaryButton
import com.directorx.editor.ui.theme.DirectorXTheme
import com.directorx.editor.ui.theme.Motion
import com.directorx.editor.ui.theme.Radius
import com.directorx.editor.ui.theme.Spacing
import java.io.File


private enum class SettingsCategory {
    EXPORT, EDITING, AI_STORAGE, APPEARANCE, APP, MEMBERSHIP
}

private data class AppLanguageOption(val tag: String, val label: String)

private val APP_LANGUAGE_OPTIONS = listOf(
    AppLanguageOption("", "Follow device language"),
    AppLanguageOption("en", "English"),
    AppLanguageOption("es", "Español"),
    AppLanguageOption("hi", "हिन्दी"),
    AppLanguageOption("bn", "বাংলা"),
    AppLanguageOption("pt-BR", "Português (Brasil)"),
    AppLanguageOption("fr", "Français"),
    AppLanguageOption("de", "Deutsch"),
    AppLanguageOption("ja", "日本語"),
    AppLanguageOption("ko", "한국어"),
    AppLanguageOption("zh-Hans", "简体中文"),
    AppLanguageOption("ar", "العربية"),
    AppLanguageOption("id", "Bahasa Indonesia"),
    AppLanguageOption("ru", "Русский"),
    AppLanguageOption("tr", "Türkçe"),
    AppLanguageOption("it", "Italiano"),
)

private fun Context.findSettingsActivityForLanguageChange(): Activity? {
    var current: Context = this
    while (true) {
        if (current is Activity) return current
        if (current !is android.content.ContextWrapper || current.baseContext === current) return null
        current = current.baseContext
    }
}

private enum class SettingsAiModelRemovalTarget {
    WHISPER,
    SEGMENTATION
}

internal data class SettingsEditorModeOption(
    val value: String,
    val label: String
)

internal fun selectedEditorModeOption(
    editorMode: String,
    options: List<SettingsEditorModeOption>
): SettingsEditorModeOption = options.firstOrNull { it.value == editorMode } ?: options.last()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onReplayTutorial: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var selectedAppearanceSection by remember { mutableStateOf<AppearanceCustomizationSection?>(null) }
    var confirmDiscardAppearance by remember { mutableStateOf(false) }
    // A fresh scroll position belongs to each Settings category and each Appearance subpage.
    val scrollState = remember(selectedCategory, selectedAppearanceSection) { ScrollState(0) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var appearanceDraft by remember(settings.uiCustomization) { mutableStateOf(settings.uiCustomization) }
    var appearanceModeDraft by remember(settings.appearanceMode) { mutableStateOf(settings.appearanceMode) }
    val appearanceHasChanges = appearanceDraft != settings.uiCustomization || appearanceModeDraft != settings.appearanceMode
    val leaveSettingsCategory: () -> Unit = {
        when {
            selectedCategory == SettingsCategory.APPEARANCE && selectedAppearanceSection != null -> selectedAppearanceSection = null
            selectedCategory == SettingsCategory.APPEARANCE && appearanceHasChanges -> confirmDiscardAppearance = true
            selectedCategory != null -> { selectedCategory = null; selectedAppearanceSection = null }
            else -> onBack()
        }
    }
    BackHandler { leaveSettingsCategory() }
    val aiModelStorage by viewModel.aiModelStorage.collectAsStateWithLifecycle()
    val diagnosticExport by viewModel.diagnosticExport.collectAsStateWithLifecycle()
    val settingsResetNotice by viewModel.settingsResetNotice.collectAsStateWithLifecycle()
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val networkAvailable by viewModel.networkAvailable.collectAsStateWithLifecycle()
    val whisperModelState by viewModel.whisperModelState.collectAsStateWithLifecycle()
    val segmentationModelState by viewModel.segmentationModelState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val selectedLanguageTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.getSystemService(android.app.LocaleManager::class.java)
            .applicationLocales.toLanguageTags().substringBefore(',')
    } else {
        context.getSharedPreferences(
            AppLanguagePreferences.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        ).getString(AppLanguagePreferences.LANGUAGE_TAG_KEY, "").orEmpty()
    }
    val selectedLanguage = APP_LANGUAGE_OPTIONS.firstOrNull { it.tag == selectedLanguageTag }
        ?: APP_LANGUAGE_OPTIONS.first()
    val editorModeOptions = listOf(
        SettingsEditorModeOption("Easy", stringResource(R.string.settings_mode_easy)),
        SettingsEditorModeOption("Pro", stringResource(R.string.settings_mode_pro))
    )
    val selectedEditorMode = selectedEditorModeOption(settings.editorMode, editorModeOptions)
    // Custom dimensions belong to an individual project, not a global default.
    // Exclude CUSTOM here; legacy persisted CUSTOM values display the safe 16:9 fallback.
    val defaultAspectRatioOptions = AspectRatio.entries.filterNot { it == AspectRatio.CUSTOM }
    val effectiveDefaultAspectRatio = resolveDefaultProjectAspectRatio(settings.defaultAspectRatio)
    val defaultExportCodec = VideoCodec.entries.firstOrNull { it.name == settings.defaultCodec } ?: VideoCodec.H264
    val defaultExportQuality = ExportQuality.entries.firstOrNull { it.name == settings.defaultExportQuality } ?: ExportQuality.HIGH
    val defaultResolutionSupport = remember(
        settings.defaultCodec, settings.defaultResolution, settings.defaultFrameRate,
        settings.defaultExportQuality, effectiveDefaultAspectRatio
    ) {
        Resolution.entries.associateWith { candidate ->
            val candidateConfig = ExportConfig(
                resolution = candidate,
                frameRate = settings.defaultFrameRate,
                codec = defaultExportCodec,
                quality = defaultExportQuality,
            )
            val (candidateWidth, candidateHeight) = candidate.forAspect(effectiveDefaultAspectRatio)
            EncoderCapabilityProbe.check(
                defaultExportCodec, candidateWidth, candidateHeight,
                settings.defaultFrameRate, candidateConfig.videoBitrate
            ).supported
        }
    }
    val defaultResolutionOptions = Resolution.entries.filter {
        defaultResolutionSupport[it] == true || it == settings.defaultResolution
    }
    val defaultFrameRateSupport = remember(
        settings.defaultCodec, settings.defaultResolution, settings.defaultFrameRate,
        settings.defaultExportQuality, effectiveDefaultAspectRatio
    ) {
        listOf(24, 30, 60, 120).associateWith { fps ->
            val candidateConfig = ExportConfig(
                resolution = settings.defaultResolution,
                frameRate = fps,
                codec = defaultExportCodec,
                quality = defaultExportQuality,
            )
            val (candidateWidth, candidateHeight) = settings.defaultResolution.forAspect(effectiveDefaultAspectRatio)
            EncoderCapabilityProbe.check(
                defaultExportCodec, candidateWidth, candidateHeight, fps, candidateConfig.videoBitrate
            ).supported
        }
    }
    val defaultFrameRateOptions = listOf(24, 30, 60, 120).filter {
        defaultFrameRateSupport[it] == true || it == settings.defaultFrameRate
    }
    val thumbnailCacheSizes = remember(context) {
        ThumbnailCachePolicy.availableSettingsSizes(
            maxMemoryBytes = Runtime.getRuntime().maxMemory(),
            isLowRamDevice = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true,
        )
    }
    val uriHandler = LocalUriHandler.current
    val compactHeightLayout = LocalConfiguration.current.screenHeightDp < 500
    val lifecycleOwner = LocalLifecycleOwner.current
    val canRemoveWhisperModel = whisperModelState == WhisperModelState.READY && aiModelStorage.whisperBytes > 0L
    val canRemoveSegmentationModel = segmentationModelState == SegmentationModelState.READY && aiModelStorage.segmentationBytes > 0L
    var pendingAiModelRemoval by remember { mutableStateOf<SettingsAiModelRemovalTarget?>(null) }
    var showPrivacyDashboard by remember { mutableStateOf(false) }
    var showOpenSourceLicenses by remember { mutableStateOf(false) }
    var notificationStatusRefreshKey by remember { mutableIntStateOf(0) }

    val projectStorage by viewModel.projectStorage.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.refreshAiModelStorage()
        viewModel.refreshProjectStorage()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationStatusRefreshKey += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DirectorXScreenBackground(
        modifier = modifier
            .fillMaxSize()
            .testTag(DirectorXTestTags.SETTINGS_SCREEN)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            SettingsHero(
                settings = settings,
                editorModeLabel = selectedEditorMode.label,
                compact = selectedCategory != null,
                onBack = leaveSettingsCategory,
                modifier = Modifier
                    .fillMaxWidth()
                    // The fixed chrome owns an opaque surface. Without it,
                    // elevated content/cards in the scrolling sibling can
                    // visually show through the header during scroll and in
                    // edge-to-edge/landscape layouts.
                    // Keep the fixed header below the system status bar in
                    // edge-to-edge portrait and landscape layouts.
                    .background(LocalDirectorXColors.current.background)
                    .testTag(DirectorXTestTags.SETTINGS_FIXED_HEADER)
            )

            if (selectedCategory == SettingsCategory.APPEARANCE) {
                val configuration = LocalConfiguration.current
                val compactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
                    configuration.screenHeightDp < 500
                when {
                    compactLandscape -> CompactAppearanceSettingsLivePreview(
                        appearanceMode = appearanceModeDraft,
                        customization = appearanceDraft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings.appearance.live_preview"),
                    )
                    !compactHeightLayout -> AppearanceSettingsLivePreview(
                        appearanceMode = appearanceModeDraft,
                        customization = appearanceDraft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                            .testTag("settings.appearance.live_preview"),
                    )
                }
            }

            // The viewport is bounded independently from its scroll content.
            // Keep the tag on the viewport for stable geometry checks, while the
            // inner Column owns the single vertical-scroll semantics/action.
            Box(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .fillMaxWidth()
                    .clipToBounds()
                    .testTag(DirectorXTestTags.SETTINGS_SCROLL_VIEWPORT)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(bottom = 24.dp)
                ) {

        aiModelStorage.feedbackMessage?.let { message ->
            SettingsFeedbackBanner(
                message = message,
                onDismiss = viewModel::dismissAiModelStorageFeedback
            )
        }
        (diagnosticExport.message ?: diagnosticExport.errorMessage)?.let { message ->
            SettingsFeedbackBanner(
                message = message,
                isError = diagnosticExport.errorMessage != null,
                onDismiss = viewModel::dismissDiagnosticExportMessage
            )
        }
        settingsResetNotice?.let {
            SettingsFeedbackBanner(
                message = stringResource(R.string.settings_reset_notice_message),
                accentOverride = LocalDirectorXColors.current.accentTertiary,
                iconOverride = Icons.Default.Info,
                onDismiss = viewModel::dismissSettingsResetNotice
            )
        }
        updateCheck.message?.let { message ->
            SettingsFeedbackBanner(
                message = message,
                isError = updateCheck.isError,
                onDismiss = viewModel::dismissUpdateCheckMessage
            )
        }

        if (selectedCategory == null) {
            SettingsCategoryOverview(onSelect = { selectedCategory = it })
        }

        if (selectedCategory == SettingsCategory.MEMBERSHIP) {
            MembershipSettingsPanel()
        }

        if (selectedCategory == SettingsCategory.EXPORT) {
        // Export Defaults
        SettingsSection(
            title = stringResource(R.string.settings_export_defaults),
            description = stringResource(R.string.settings_export_defaults_description)
        ) {
            SettingsDropdown(
                icon = Icons.Default.Movie,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_default_resolution),
                description = stringResource(R.string.settings_default_resolution_description),
                value = settings.defaultResolution.label,
                options = defaultResolutionOptions.map { it.label },
                onSelected = { idx -> viewModel.setResolution(defaultResolutionOptions[idx]) }
            )
            SettingsDropdown(
                icon = Icons.Default.Schedule,
                accent = LocalDirectorXColors.current.accent,
                label = stringResource(R.string.settings_default_frame_rate),
                description = stringResource(R.string.settings_default_frame_rate_description),
                value = "${settings.defaultFrameRate}fps",
                options = defaultFrameRateOptions.map { "${it}fps" },
                onSelected = { idx -> viewModel.setFrameRate(defaultFrameRateOptions[idx]) }
            )
            SettingsDropdown(
                icon = Icons.Default.CropSquare,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_default_aspect_ratio),
                description = stringResource(R.string.settings_default_aspect_ratio_description),
                value = effectiveDefaultAspectRatio.label,
                options = defaultAspectRatioOptions.map { it.label },
                onSelected = { idx -> viewModel.setAspectRatio(defaultAspectRatioOptions[idx]) }
            )
            SettingsDropdown(
                icon = Icons.Default.Memory,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_default_codec),
                description = stringResource(R.string.settings_default_codec_description),
                value = listOf("H.264", "H.265 (HEVC)", "AV1", "VP9")[
                    listOf("H264", "HEVC", "AV1", "VP9").indexOf(settings.defaultCodec).coerceAtLeast(0)
                ],
                options = listOf("H.264", "H.265 (HEVC)", "AV1", "VP9"),
                onSelected = { viewModel.setDefaultCodec(listOf("H264", "HEVC", "AV1", "VP9")[it]) }
            )
            SettingsTile(
                icon = Icons.Default.Palette,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_project_color_policy),
                description = stringResource(R.string.settings_project_color_policy_description)
            ) {
                SettingsStatusBadge(
                    text = stringResource(R.string.settings_project_color_new_default),
                    accent = LocalDirectorXColors.current.accentSecondary
                )
            }
        }

        // Export Notifications
        SettingsSection(
            title = stringResource(R.string.settings_export_notifications),
            description = stringResource(R.string.settings_export_notifications_description)
        ) {
            SettingsNotificationPermissionRow(
                context = context,
                refreshKey = notificationStatusRefreshKey
            )
        }

        }
        if (selectedCategory == SettingsCategory.EDITING) {
        // Timeline
        SettingsSection(
            title = stringResource(R.string.settings_timeline),
            description = stringResource(R.string.settings_timeline_description)
        ) {
            SettingsToggle(
                icon = Icons.Default.Save,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_auto_save),
                description = stringResource(R.string.settings_auto_save_description),
                checked = settings.autoSaveEnabled,
                onChanged = { viewModel.setAutoSave(it) }
            )
            if (settings.autoSaveEnabled) {
                SettingsSlider(
                    icon = Icons.Default.Schedule,
                    accent = LocalDirectorXColors.current.accent,
                    label = stringResource(R.string.settings_auto_save_interval),
                    description = stringResource(R.string.settings_auto_save_description),
                    value = settings.autoSaveIntervalSec.toFloat(),
                    range = 15f..300f,
                    valueLabel = "${settings.autoSaveIntervalSec}s",
                    onChanged = { viewModel.setAutoSaveInterval(it.toInt()) }
                )
            }
            SettingsDropdown(
                icon = Icons.Default.Tune,
                accent = LocalDirectorXColors.current.accent,
                label = stringResource(R.string.settings_proxy_resolution),
                description = stringResource(R.string.settings_proxy_resolution_description),
                value = settings.proxyResolution.label,
                options = ProxyResolution.entries.map { it.label },
                onSelected = { idx -> viewModel.setProxyResolution(ProxyResolution.entries[idx]) }
            )
            SettingsSwitch(
                icon = Icons.Default.Layers,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_enable_proxy),
                description = stringResource(R.string.settings_enable_proxy_description),
                checked = settings.proxyEnabled,
                onChanged = { viewModel.setProxyEnabled(it) }
            )
            SettingsSwitch(
                icon = Icons.Default.GraphicEq,
                accent = LocalDirectorXColors.current.success,
                label = stringResource(R.string.settings_show_waveforms),
                description = stringResource(R.string.settings_show_waveforms_desc),
                checked = settings.showWaveforms,
                onChanged = { viewModel.setShowWaveforms(it) }
            )
            SettingsSwitch(
                icon = Icons.Default.MusicNote,
                accent = LocalDirectorXColors.current.success,
                label = stringResource(R.string.settings_snap_beat),
                description = stringResource(R.string.settings_snap_beat_desc),
                checked = settings.snapToBeat,
                onChanged = { viewModel.setSnapToBeat(it) }
            )
            SettingsSwitch(
                icon = Icons.Default.Bookmark,
                accent = LocalDirectorXColors.current.warning,
                label = stringResource(R.string.settings_snap_markers),
                description = stringResource(R.string.settings_snap_markers_desc),
                checked = settings.snapToMarker,
                onChanged = { viewModel.setSnapToMarker(it) }
            )
            SettingsChoiceHeader(
                icon = Icons.Default.ViewStream,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_default_track_height),
                description = stringResource(R.string.settings_default_track_height_description)
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(48, 64, 80, 96).forEach { height ->
                    DirectorXFilterChip(
                        selected = settings.defaultTrackHeight == height,
                        onClick = { viewModel.setDefaultTrackHeight(height) },
                        text = "${height}dp",
                        accent = LocalDirectorXColors.current.accentSecondary,
                        icon = if (settings.defaultTrackHeight == height) Icons.Default.Check else null
                    )
                }
            }
        }

        }
        if (selectedCategory == SettingsCategory.AI_STORAGE) {
        // AI Models
        SettingsSection(
            title = stringResource(R.string.settings_ai_models),
            description = stringResource(R.string.settings_ai_models_description)
        ) {
                GraniteTtmInstallerPanel(
                    installed = viewModel.isGraniteTtmModelInstalled(),
                    onInstall = viewModel::installGraniteTtmModel,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                SettingsSwitch(
                    icon = Icons.Default.Wifi,
                    accent = LocalDirectorXColors.current.accent,
                    label = stringResource(R.string.settings_ai_wifi_only),
                    description = stringResource(R.string.settings_ai_wifi_only_description),
                    checked = settings.aiModelWifiOnly,
                    onChanged = viewModel::setAiModelWifiOnly
                )
                SettingsSwitch(
                    icon = Icons.Default.PrivacyTip,
                    accent = LocalDirectorXColors.current.success,
                    label = stringResource(R.string.settings_mediapipe_consent),
                    description = stringResource(R.string.settings_mediapipe_consent_description),
                    checked = settings.mediaPipeConsentVersion >=
                        com.directorx.editor.engine.MediaPipeUsageGate.CONSENT_VERSION,
                    onChanged = viewModel::setMediaPipeConsent
                )
                SettingsStorageOverview(
                    totalBytes = aiModelStorage.totalBytes,
                    whisperBytes = aiModelStorage.whisperBytes,
                    segmentationBytes = aiModelStorage.segmentationBytes
                )
                SettingsAiModelRow(
                    icon = Icons.Default.RecordVoiceOver,
                    accent = LocalDirectorXColors.current.accentTertiary,
                    label = stringResource(R.string.settings_whisper_model),
                    description = stringResource(R.string.ai_whisper_description),
                    stateLabel = whisperModelState.displayLabel(),
                    storageLabel = modelStorageLabel(aiModelStorage.whisperBytes, stringResource(R.string.settings_whisper_size)),
                    canRemove = canRemoveWhisperModel,
                    networkAvailable = networkAvailable,
                    isError = whisperModelState == WhisperModelState.ERROR,
                    isBusy = aiModelStorage.isRemovingWhisper || whisperModelState == WhisperModelState.DOWNLOADING,
                    actionLabel = if (canRemoveWhisperModel) {
                        stringResource(R.string.remove)
                    } else {
                        stringResource(R.string.download)
                    },
                    actionIcon = if (canRemoveWhisperModel) {
                        Icons.Default.Delete
                    } else {
                        Icons.Default.Download
                    },
                    onAction = if (canRemoveWhisperModel) {
                        { pendingAiModelRemoval = SettingsAiModelRemovalTarget.WHISPER }
                    } else {
                        viewModel::downloadWhisperModel
                    }
                )
                SettingsAiModelRow(
                    icon = Icons.Default.PersonOff,
                    accent = LocalDirectorXColors.current.success,
                    label = stringResource(R.string.settings_segmentation_model),
                    description = stringResource(R.string.ai_segmentation_description),
                    stateLabel = segmentationModelState.displayLabel(),
                    storageLabel = modelStorageLabel(aiModelStorage.segmentationBytes, stringResource(R.string.settings_segmentation_size)),
                    canRemove = canRemoveSegmentationModel,
                    networkAvailable = networkAvailable,
                    isError = segmentationModelState == SegmentationModelState.ERROR,
                    isBusy = aiModelStorage.isRemovingSegmentation || segmentationModelState == SegmentationModelState.DOWNLOADING,
                    actionLabel = if (canRemoveSegmentationModel) {
                        stringResource(R.string.remove)
                    } else {
                        stringResource(R.string.download)
                    },
                    actionIcon = if (canRemoveSegmentationModel) {
                        Icons.Default.Delete
                    } else {
                        Icons.Default.Download
                    },
                    onAction = if (canRemoveSegmentationModel) {
                        { pendingAiModelRemoval = SettingsAiModelRemovalTarget.SEGMENTATION }
                    } else {
                        viewModel::downloadSegmentationModel
                    }
                )
                SettingsTile(
                    icon = Icons.Default.Mic,
                    accent = LocalDirectorXColors.current.accentTertiary,
                    label = stringResource(R.string.settings_piper_model),
                    description = stringResource(R.string.settings_piper_system_voice_description)
                ) {
                    SettingsStatusBadge(
                        text = stringResource(R.string.settings_piper_system_voice_status),
                        accent = LocalDirectorXColors.current.accentTertiary
                    )
                }
            }

        // Project Storage
        SettingsSection(
            title = stringResource(R.string.settings_project_storage_title),
            description = stringResource(
                R.string.settings_project_storage_media,
                formatStorageBytes(projectStorage.managedMediaBytes)
            )
        ) {
            SettingsTile(
                icon = Icons.Default.Storage,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_project_storage_title),
                description = stringResource(
                    R.string.settings_project_storage_proxy,
                    formatStorageBytes(projectStorage.proxyCacheBytes)
                )
            ) {
                SettingsStatusBadge(
                    text = formatStorageBytes(projectStorage.totalBytes),
                    accent = if (projectStorage.totalBytes > 0L) LocalDirectorXColors.current.accentTertiary else LocalDirectorXColors.current.overlay
                )
            }
            if (projectStorage.proxyCacheBytes > 0L) {
                SettingsActionRow(
                    icon = Icons.Default.DeleteSweep,
                    accent = LocalDirectorXColors.current.accentTertiary,
                    label = stringResource(R.string.settings_clear_proxy_cache),
                    description = formatStorageBytes(projectStorage.proxyCacheBytes),
                    actionLabel = if (projectStorage.isClearingProxies) "…" else stringResource(R.string.settings_clear_proxy_cache),
                    actionIcon = Icons.Default.DeleteSweep,
                    onClick = viewModel::clearProxyCache
                )
            }
        }
        projectStorage.feedbackMessage?.let { message ->
            SettingsFeedbackBanner(message = message, onDismiss = viewModel::dismissProjectStorageFeedback)
        }

        }
        if (selectedCategory == SettingsCategory.APP) {
        SettingsSection(
            title = stringResource(R.string.settings_language_section_title),
            description = stringResource(R.string.settings_language_section_description)
        ) {
            SettingsDropdown(
                icon = Icons.Default.Language,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_language_label),
                description = stringResource(R.string.settings_language_description),
                value = selectedLanguage.label,
                options = APP_LANGUAGE_OPTIONS.map { it.label },
                onSelected = { index ->
                    val selected = APP_LANGUAGE_OPTIONS[index]
                    context.getSharedPreferences(
                        AppLanguagePreferences.PREFERENCES_NAME,
                        Context.MODE_PRIVATE,
                    ).edit().putString(AppLanguagePreferences.LANGUAGE_TAG_KEY, selected.tag).apply()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val locales = if (selected.tag.isBlank()) {
                            LocaleList.getEmptyLocaleList()
                        } else {
                            LocaleList.forLanguageTags(selected.tag)
                        }
                        context.getSystemService(android.app.LocaleManager::class.java)
                            .applicationLocales = locales
                    } else {
                        context.findSettingsActivityForLanguageChange()?.recreate()
                    }
                }
            )
        }

        // Editor
        SettingsSection(
            title = stringResource(R.string.settings_editor),
            description = stringResource(R.string.settings_editor_description)
        ) {
            SettingsDropdown(
                icon = Icons.Default.Tune,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_default_mode),
                description = stringResource(R.string.settings_default_mode_description),
                value = selectedEditorMode.label,
                options = editorModeOptions.map { it.label },
                onSelected = { viewModel.setEditorMode(editorModeOptions[it].value) }
            )
            SettingsToggle(
                icon = Icons.Default.TouchApp,
                accent = LocalDirectorXColors.current.accent,
                label = stringResource(R.string.settings_haptic_feedback),
                description = stringResource(R.string.settings_haptic_desc),
                checked = settings.hapticEnabled,
                onChanged = { viewModel.setHapticEnabled(it) }
            )
            SettingsChoiceHeader(
                icon = Icons.Default.PhotoLibrary,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_thumbnail_cache),
                description = stringResource(R.string.settings_thumbnail_cache_description)
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val choices: List<Pair<Int?, String>> = listOf(null to stringResource(R.string.settings_thumbnail_cache_automatic)) +
                    thumbnailCacheSizes.map { size -> size to "$size MB" }
                choices.forEach { (size, label) ->
                    DirectorXFilterChip(
                        selected = settings.thumbnailCacheSizeMb == size,
                        onClick = {
                            if (size == null) viewModel.setThumbnailCacheAutomatic()
                            else viewModel.setThumbnailCacheSize(size)
                        },
                        text = label,
                        accent = LocalDirectorXColors.current.accentTertiary,
                        icon = if (settings.thumbnailCacheSizeMb == size) Icons.Default.Check else null
                    )
                }
            }
            SettingsChoiceHeader(
                icon = Icons.Default.HighQuality,
                accent = LocalDirectorXColors.current.warning,
                label = stringResource(R.string.settings_export_quality),
                description = stringResource(R.string.settings_export_quality_description)
            )
            val qualityLabels = listOf(
                "LOW" to stringResource(R.string.settings_quality_small),
                "MEDIUM" to stringResource(R.string.settings_quality_balanced),
                "HIGH" to stringResource(R.string.settings_quality_best)
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                qualityLabels.forEach { (key, label) ->
                    DirectorXFilterChip(
                        selected = settings.defaultExportQuality == key,
                        onClick = { viewModel.setDefaultExportQuality(key) },
                        text = label,
                        accent = LocalDirectorXColors.current.warning,
                        icon = if (settings.defaultExportQuality == key) Icons.Default.Check else null
                    )
                }
            }
        }

        // Tutorial
        SettingsSection(
            title = stringResource(R.string.settings_tutorial),
            description = stringResource(R.string.settings_tutorial_description)
        ) {
            SettingsTile(
                icon = Icons.Default.School,
                accent = LocalDirectorXColors.current.accent,
                label = stringResource(R.string.settings_replay_tutorial),
                description = stringResource(R.string.settings_replay_tutorial_row_description),
                onClick = onReplayTutorial,
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_REPLAY_TUTORIAL)
            ) {
                DirectorXMetricPill(
                    text = stringResource(R.string.settings_replay_tutorial_action),
                    accent = LocalDirectorXColors.current.accent
                )
            }
        }

        // Diagnostics
        SettingsSection(
            title = stringResource(R.string.settings_diagnostics),
            description = stringResource(R.string.settings_diagnostics_description)
        ) {
            SettingsSwitch(
                icon = Icons.Default.ViewStream,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_diagnostic_timeline_shape),
                description = stringResource(R.string.settings_diagnostic_timeline_shape_description),
                checked = settings.includeDiagnosticTimelineShape,
                onChanged = viewModel::setIncludeDiagnosticTimelineShape
            )
            SettingsSwitch(
                icon = Icons.Default.BugReport,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_diagnostic_raw_error_text),
                description = stringResource(R.string.settings_diagnostic_raw_error_text_description),
                checked = settings.includeDiagnosticRawErrorText,
                onChanged = viewModel::setIncludeDiagnosticRawErrorText
            )
            SettingsSwitch(
                icon = Icons.Default.Memory,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_diagnostic_heap_dump),
                description = stringResource(R.string.settings_diagnostic_heap_dump_description),
                checked = settings.includeDiagnosticHeapDump,
                onChanged = viewModel::setIncludeDiagnosticHeapDump
            )
            SettingsDiagnosticExportRow(
                state = diagnosticExport,
                onExport = viewModel::exportDiagnosticBundle,
                onShare = { bundle ->
                    shareDiagnosticBundle(
                        context = context,
                        bundle = bundle,
                        onFailure = viewModel::reportDiagnosticShareFailure
                    )
                }
            )
        }

        // Privacy (R5.5c UI) — opens the PrivacyDashboardPanel in a dialog.
        // Engine helpers (groupForDisplay / controlSummary) are pure so the
        // panel re-renders without any view-model state today.
        SettingsSection(
            title = stringResource(R.string.settings_privacy_section_title),
            description = stringResource(R.string.settings_privacy_section_description)
        ) {
            SettingsActionRow(
                icon = Icons.Default.Shield,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_privacy_open_label),
                description = stringResource(R.string.settings_privacy_open_description),
                actionLabel = stringResource(R.string.settings_privacy_open_action),
                onClick = { showPrivacyDashboard = true },
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_PRIVACY_OPEN)
            )
        }

        // Third-party notices
        SettingsSection(
            title = stringResource(R.string.settings_open_source_licenses_section_title),
            description = stringResource(R.string.settings_open_source_licenses_section_description)
        ) {
            SettingsActionRow(
                icon = Icons.Default.Info,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_open_source_licenses),
                description = stringResource(R.string.settings_open_source_licenses_description),
                actionLabel = stringResource(R.string.settings_open_source_licenses_action),
                onClick = { showOpenSourceLicenses = true },
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_LICENSES_OPEN)
            )
        }

        // Updates (sideload / GitHub-release installs only). Compiled out when
        // the build opts out via BuildConfig.UPDATE_CHECK_AVAILABLE.
        if (BuildConfig.UPDATE_CHECK_AVAILABLE) {
            SettingsSection(
                title = stringResource(R.string.settings_updates_section_title),
                description = stringResource(R.string.settings_updates_section_description)
            ) {
                SettingsSwitch(
                    icon = Icons.Default.SystemUpdate,
                    accent = LocalDirectorXColors.current.accent,
                    label = stringResource(R.string.settings_update_check_label),
                    description = stringResource(R.string.settings_update_check_description),
                    checked = settings.updateCheckEnabled,
                    onChanged = viewModel::setUpdateCheckEnabled
                )
                if (settings.updateCheckEnabled) {
                    if (updateCheck.updateAvailable) {
                        SettingsActionRow(
                            icon = Icons.Default.NewReleases,
                            accent = LocalDirectorXColors.current.success,
                            label = stringResource(
                                R.string.settings_update_available_label,
                                updateCheck.latestVersion.orEmpty()
                            ),
                            description = stringResource(
                                if (networkAvailable) {
                                    R.string.settings_update_available_description
                                } else {
                                    R.string.settings_update_offline
                                }
                            ),
                            actionLabel = stringResource(R.string.settings_update_view_action),
                            actionIcon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = { updateCheck.releaseUrl?.let { uriHandler.openUri(it) } },
                            enabled = networkAvailable,
                        )
                    } else {
                        SettingsActionRow(
                            icon = Icons.Default.SystemUpdate,
                            accent = LocalDirectorXColors.current.accent,
                            label = stringResource(R.string.settings_update_check_now_label),
                            description = stringResource(R.string.settings_update_check_now_description),
                            actionLabel = if (updateCheck.isChecking) {
                                stringResource(R.string.settings_update_checking_action)
                            } else {
                                stringResource(R.string.settings_update_check_now_action)
                            },
                            actionIcon = Icons.Default.Refresh,
                            onClick = { if (!updateCheck.isChecking) viewModel.checkForUpdate() },
                            enabled = networkAvailable && !updateCheck.isChecking,
                        )
                    }
                }
            }
        }

        } // End SettingsCategory.APP content

        // About is shown only on the main Settings overview, at the very bottom.
        if (selectedCategory == null) {
            // About
            SettingsSection(
                title = stringResource(R.string.settings_about),
                description = stringResource(R.string.settings_about_description)
            ) {
                SettingsInfo(Icons.Default.Info, stringResource(R.string.settings_version), BuildConfig.VERSION_NAME, LocalDirectorXColors.current.accent)
                SettingsInfo(Icons.Default.AutoAwesome, stringResource(R.string.brand_credit), "AssayFlux", LocalDirectorXColors.current.accentTertiary)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, start = 4.dp, end = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_author_section_heading),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.settings_author_section_description),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 14.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        val signatureIsDarkAppearance = LocalDirectorXColors.current.mode in setOf(
                            AppearanceMode.MIDNIGHT_CINEMA,
                            AppearanceMode.GRAPHITE_LUXE,
                        )
                        Image(
                            painter = painterResource(R.drawable.assayflux_signature),
                            contentDescription = "Md Safarujjaman's signature",
                            contentScale = ContentScale.Fit,
                            colorFilter = if (signatureIsDarkAppearance) {
                                ColorFilter.tint(LocalDirectorXColors.current.subtextStrong)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .width(112.dp)
                                .height(56.dp)
                        )
                        Text(
                            text = "Md Safarujjaman",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
    
        }

            if (selectedCategory == SettingsCategory.APPEARANCE) {
                // Use the settings page's single parent scroll container. A nested,
                // fixed-height viewport clipped the customization controls on phones
                // and created competing scroll gestures in landscape.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DirectorXTestTags.SETTINGS_APPEARANCE_SCROLL)
                ) {
                    SettingsSection(
                        title = stringResource(R.string.settings_customization_title),
                        description = stringResource(R.string.settings_customization_description)
                    ) {
                        Column(modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION)) {
                            AppearanceCustomizationPanel(
                                value = appearanceDraft,
                                onChange = { appearanceDraft = it },
                                onPreset = { appearanceDraft = UiCustomization.defaultsFor(it) },
                                onReset = { appearanceDraft = UiCustomization() },
                                appearanceMode = appearanceModeDraft,
                                onAppearanceModeChange = { appearanceModeDraft = it },
                                selectedSection = selectedAppearanceSection,
                                onSectionSelected = { selectedAppearanceSection = it },
                            )
                        }
                    }
                }
            }


            Spacer(Modifier.height(Spacing.xxl))
                }
            }
        if (selectedCategory == SettingsCategory.APPEARANCE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LocalDirectorXColors.current.background)
                    .testTag("settings.appearance.apply_bar"),
            ) {
                HorizontalDivider(color = LocalDirectorXColors.current.cardStroke)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DirectorXSecondaryButton(
                        text = stringResource(R.string.appearance_discard),
                        onClick = { confirmDiscardAppearance = true },
                        compact = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("settings.appearance.discard"),
                    )
                    DirectorXPrimaryButton(
                        text = stringResource(R.string.appearance_color_apply),
                        onClick = { viewModel.applyAppearanceSettings(appearanceModeDraft, appearanceDraft) },
                        enabled = appearanceHasChanges,
                        compact = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("settings.appearance.apply"),
                    )
                }
            }
        }
        }


        pendingAiModelRemoval?.let { target ->
            SettingsAiModelRemovalConfirmDialog(
                target = target,
                storageLabel = when (target) {
                    SettingsAiModelRemovalTarget.WHISPER -> formatStorageBytes(aiModelStorage.whisperBytes)
                    SettingsAiModelRemovalTarget.SEGMENTATION -> formatStorageBytes(aiModelStorage.segmentationBytes)
                },
                onDismissRequest = { pendingAiModelRemoval = null },
                onConfirm = {
                    when (target) {
                        SettingsAiModelRemovalTarget.WHISPER -> viewModel.removeWhisperModel()
                        SettingsAiModelRemovalTarget.SEGMENTATION -> viewModel.removeSegmentationModel()
                    }
                    pendingAiModelRemoval = null
                }
            )
        }

        if (showPrivacyDashboard) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showPrivacyDashboard = false }
            ) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(Radius.xxl),
                    color = LocalDirectorXColors.current.panelHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 480.dp, max = 640.dp)
                        .testTag(DirectorXTestTags.SETTINGS_PRIVACY_DASHBOARD)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        ) {
                            val privacyActionLabels = privacyDashboardActionLabels()
                            PrivacyDashboardPanel(
                                actionsFor = { entry ->
                                    privacyDashboardActions(
                                        entry = entry,
                                        canRemoveWhisperModel = canRemoveWhisperModel,
                                        canRemoveSegmentationModel = canRemoveSegmentationModel,
                                        mediaPipeConsentGranted = settings.mediaPipeConsentVersion >=
                                            com.directorx.editor.engine.MediaPipeUsageGate.CONSENT_VERSION,
                                        updateCheckEnabled = settings.updateCheckEnabled,
                                        onExportDiagnostics = {
                                            showPrivacyDashboard = false
                                            viewModel.exportDiagnosticBundle()
                                        },
                                        onRemoveWhisperModel = {
                                            showPrivacyDashboard = false
                                            pendingAiModelRemoval = SettingsAiModelRemovalTarget.WHISPER
                                        },
                                        onRemoveSegmentationModel = {
                                            showPrivacyDashboard = false
                                            pendingAiModelRemoval = SettingsAiModelRemovalTarget.SEGMENTATION
                                        },
                                        onRevokeMediaPipeConsent = { viewModel.setMediaPipeConsent(false) },
                                        onDisableUpdateCheck = { viewModel.setUpdateCheckEnabled(false) },
                                        labels = privacyActionLabels,
                                    )
                                }
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            DirectorXSecondaryButton(
                                text = stringResource(R.string.settings_privacy_close),
                                onClick = { showPrivacyDashboard = false },
                                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_PRIVACY_CLOSE)
                            )
                        }
                    }
                }
            }
        }


        if (showOpenSourceLicenses) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showOpenSourceLicenses = false }
            ) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(Radius.xxl),
                    color = LocalDirectorXColors.current.panelHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(560.dp)
                        .testTag(DirectorXTestTags.SETTINGS_LICENSES_DIALOG)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        ) {
                            OpenSourceLicensesPanel()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            DirectorXSecondaryButton(
                                text = stringResource(R.string.settings_open_source_licenses_close),
                                onClick = { showOpenSourceLicenses = false },
                                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_LICENSES_CLOSE)
                            )
                        }
                    }
                }
            }

            }

        if (confirmDiscardAppearance) {
            AlertDialog(
                onDismissRequest = { confirmDiscardAppearance = false },
                title = { Text(stringResource(R.string.auto_edit_discard)) },
                confirmButton = {
                    TextButton(onClick = {
                        appearanceDraft = settings.uiCustomization
                        appearanceModeDraft = settings.appearanceMode
                        confirmDiscardAppearance = false
                        selectedAppearanceSection = null
                        selectedCategory = null
                    }) { Text(stringResource(R.string.auto_edit_discard)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDiscardAppearance = false }) {
                        Text(stringResource(R.string.appearance_color_cancel))
                    }
                },
            )
        }
    }
}


private fun settingsDisplayName(value: String): String =
    value.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun CompactAppearanceSettingsLivePreview(
    appearanceMode: AppearanceMode,
    customization: UiCustomization,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDirectorXColors.current
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(58.dp),
        color = colors.panel,
        shape = RoundedCornerShape(customization.cardRadiusDp.dp),
        shadowElevation = customizationShadowElevation(),
        border = BorderStroke(1.dp, colors.cardStroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_customization_title),
                    color = colors.text,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
                Text(
                    text = settingsDisplayName(appearanceMode.name),
                    color = colors.subtext,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            listOf(colors.accent, colors.accentSecondary, colors.surface, colors.panelHighest).forEach { swatch ->
                Surface(
                    modifier = Modifier.size(18.dp),
                    color = swatch,
                    shape = RoundedCornerShape(customization.buttonRadiusDp.dp),
                    border = BorderStroke(1.dp, colors.cardStroke),
                ) {}
            }
        }
    }
}

@Composable
private fun AppearanceSettingsLivePreview(
    appearanceMode: AppearanceMode,
    customization: UiCustomization,
    modifier: Modifier = Modifier,
) {
    DirectorXTheme(appearanceMode = appearanceMode, uiCustomization = customization) {
        val colors = LocalDirectorXColors.current
        val densityScale = customization.overallScalePercent / 100f *
            customization.spacingScalePercent / 100f *
            when (customization.density) {
                com.directorx.editor.engine.UiDensity.COMPACT -> 0.9f
                com.directorx.editor.engine.UiDensity.STANDARD -> 1f
                com.directorx.editor.engine.UiDensity.SPACIOUS -> 1.1f
            }
        val buttonScale = customization.buttonScalePercent / 100f
        val iconScale = customization.iconScalePercent / 100f
        val toolbarScale = customization.toolbarScalePercent / 100f
        val cardPaddingScale = customization.cardPaddingScalePercent / 100f
        val tinyGap = (5.dp * densityScale).coerceAtLeast(2.dp)
        Surface(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            color = colors.panel,
            shape = RoundedCornerShape(customization.cardRadiusDp.dp),
            shadowElevation = customizationShadowElevation(),
            border = BorderStroke(1.dp, colors.cardStroke),
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = (10.dp * cardPaddingScale * densityScale).coerceAtLeast(6.dp),
                    vertical = (7.dp * cardPaddingScale * densityScale).coerceAtLeast(4.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(tinyGap),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_customization_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.appearance_customization_intro),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.subtext,
                            maxLines = 1,
                        )
                    }
                    Surface(
                        color = colors.selectedSurface,
                        shape = RoundedCornerShape(customization.chipRadiusDp.dp),
                    ) {
                        Text(
                            text = settingsDisplayName(appearanceMode.name),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            color = colors.text,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }

                // A miniature toolbar exposes toolbar and icon scale plus the
                // independent icon-button radius without consuming much height.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((29.dp * toolbarScale).coerceAtLeast(22.dp))
                        .background(colors.surface, RoundedCornerShape(customization.editorPanelRadiusDp.dp))
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size((15.dp * iconScale).coerceIn(11.dp, 20.dp)),
                    )
                    Text(
                        text = stringResource(R.string.settings_customization_title),
                        modifier = Modifier.weight(1f),
                        color = colors.text,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Surface(
                        color = colors.selectedSurface,
                        shape = RoundedCornerShape(customization.iconButtonRadiusDp.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier
                                .padding(4.dp)
                                .size((13.dp * iconScale).coerceIn(10.dp, 18.dp)),
                        )
                    }
                }

                // Heading, body and label samples use the actual customized
                // Material typography, including family, weight, tracking and line height.
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = stringResource(R.string.appearance_font_preview_sample),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text,
                        maxLines = 1,
                        modifier = Modifier.testTag("settings.appearance.preview.typography.heading"),
                    )
                    Text(
                        text = stringResource(R.string.appearance_customization_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.subtext,
                        maxLines = 1,
                        modifier = Modifier.testTag("settings.appearance.preview.typography.body"),
                    )
                    Text(
                        text = stringResource(R.string.appearance_font_weight),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        maxLines = 1,
                        modifier = Modifier.testTag("settings.appearance.preview.typography.label"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = colors.accent,
                        shape = RoundedCornerShape(customization.buttonRadiusDp.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_color_apply),
                            modifier = Modifier.padding(
                                horizontal = (9.dp * buttonScale).coerceAtLeast(6.dp),
                                vertical = (5.dp * buttonScale).coerceAtLeast(3.dp),
                            ),
                            color = colors.onAccent,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    Surface(
                        color = colors.selectedSurface,
                        shape = RoundedCornerShape(customization.chipRadiusDp.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_section_open),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            color = colors.accent,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                    Surface(
                        modifier = Modifier.weight(1f).height((25.dp * buttonScale).coerceAtLeast(19.dp)),
                        color = colors.surfaceHigh,
                        shape = RoundedCornerShape(customization.fieldRadiusDp.dp),
                        border = BorderStroke(1.dp, colors.cardStroke),
                    ) {
                        Box(contentAlignment = Alignment.CenterStart) {
                            Text(
                                text = stringResource(R.string.appearance_font_weight),
                                modifier = Modifier.padding(horizontal = 6.dp),
                                color = colors.subtext,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // All seven override channels are shown independently, including
                // surface and card, which were previously conflated or omitted.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        colors.accent,
                        colors.accentSecondary,
                        colors.background,
                        colors.surface,
                        colors.panelHighest,
                        colors.cardStroke,
                        colors.selectedSurface,
                    ).forEachIndexed { index, swatch ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(13.dp)
                                .testTag("settings.appearance.preview.color.$index"),
                            color = swatch,
                            shape = RoundedCornerShape(
                                when (index) {
                                    0 -> customization.buttonRadiusDp.dp
                                    1 -> customization.chipRadiusDp.dp
                                    2 -> customization.cardRadiusDp.dp
                                    3 -> customization.fieldRadiusDp.dp
                                    4 -> customization.dialogRadiusDp.dp
                                    5 -> customization.bottomSheetRadiusDp.dp
                                    else -> customization.navigationRadiusDp.dp
                                }
                            ),
                            border = BorderStroke(1.dp, colors.cardStroke),
                        ) {}
                    }
                }

                // Individual component geometries and shadow are represented
                // with dedicated samples instead of assuming one radius fits all.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        customization.iconButtonRadiusDp,
                        customization.dialogRadiusDp,
                        customization.bottomSheetRadiusDp,
                        customization.editorPanelRadiusDp,
                        customization.navigationRadiusDp,
                    ).forEachIndexed { index, radius ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(19.dp)
                                .testTag("settings.appearance.preview.shape.$index"),
                            color = if (index % 2 == 0) colors.panelHighest else colors.selectedSurface,
                            shape = RoundedCornerShape(radius.dp),
                            shadowElevation = customizationShadowElevation(),
                            border = BorderStroke(1.dp, colors.cardStroke),
                        ) {}
                    }
                }

                // A real, tappable sample makes the selected press-feedback policy observable.
                // Ripple uses the app indication; Highlight animates the sample surface;
                // None deliberately suppresses both visual responses.
                val previewInteraction = remember { MutableInteractionSource() }
                val previewPressed by previewInteraction.collectIsPressedAsState()
                val feedbackHighlight = customization.pressFeedback ==
                    com.directorx.editor.engine.UiPressFeedback.HIGHLIGHT && previewPressed
                val previewMotionEnabled = customization.motion != com.directorx.editor.engine.UiMotion.NONE
                val previewPressColor by animateColorAsState(
                    targetValue = if (feedbackHighlight) colors.selectedSurface else colors.surface,
                    animationSpec = tween(
                        durationMillis = if (previewMotionEnabled) {
                            (90 * customization.transitionDurationScalePercent / 100).coerceAtLeast(1)
                        } else 0,
                    ),
                    label = "appearancePreviewPressColor",
                )
                val previewPressScale by animateFloatAsState(
                    targetValue = if (previewPressed && customization.pressFeedback !=
                        com.directorx.editor.engine.UiPressFeedback.NONE) {
                        1f - (0.015f * customization.motionIntensityPercent / 100f)
                    } else 1f,
                    animationSpec = tween(
                        durationMillis = if (previewMotionEnabled) {
                            (90 * customization.transitionDurationScalePercent / 100).coerceAtLeast(1)
                        } else 0,
                    ),
                    label = "appearancePreviewPressScale",
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .graphicsLayer {
                            scaleX = previewPressScale
                            scaleY = previewPressScale
                        }
                        .clickable(
                            interactionSource = previewInteraction,
                            indication = if (customization.pressFeedback ==
                                com.directorx.editor.engine.UiPressFeedback.RIPPLE) {
                                LocalIndication.current
                            } else null,
                            role = Role.Button,
                            onClick = {},
                        )
                        .testTag("settings.appearance.preview.press_feedback_sample"),
                    color = previewPressColor,
                    shape = RoundedCornerShape(customization.buttonRadiusDp.dp),
                    border = BorderStroke(1.dp, colors.cardStroke),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.appearance_color_apply),
                            color = colors.text,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }

                // Motion and feedback have no meaningful still-frame animation;
                // show their exact selected policies and timing so they are not hidden.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Motion: ${settingsDisplayName(customization.motion.name)}",
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.motion"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Text(
                        text = "Feedback: ${settingsDisplayName(customization.pressFeedback.name)}",
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.feedback"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Text(
                        text = "Shadow: ${settingsDisplayName(customization.shadow.name)}",
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.shadow"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "Motion ${customization.motionIntensityPercent}% · Duration ${customization.transitionDurationScalePercent}%",
                    modifier = Modifier.testTag("settings.appearance.preview.motion_timing"),
                    color = colors.subtext,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryOverview(onSelect: (SettingsCategory) -> Unit) {
    val colors = LocalDirectorXColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        listOf(
            Triple(
                SettingsCategory.EXPORT,
                "Export & Delivery",
                stringResource(R.string.settings_export_defaults_description)
            ),
            Triple(
                SettingsCategory.EDITING,
                "Editing & Timeline",
                stringResource(R.string.settings_timeline_description)
            ),
            Triple(
                SettingsCategory.AI_STORAGE,
                "AI & Project Storage",
                stringResource(R.string.settings_ai_models_description)
            ),
            Triple(
                SettingsCategory.APPEARANCE,
                stringResource(R.string.settings_customization_title),
                stringResource(R.string.settings_customization_description)
            ),
            Triple(
                SettingsCategory.APP,
                "App & Preferences",
                stringResource(R.string.settings_subtitle)
            ),
            Triple(
                SettingsCategory.MEMBERSHIP,
                stringResource(R.string.settings_membership_title),
                stringResource(R.string.settings_membership_subtitle)
            )
        ).forEach { (category, title, description) ->
            val (icon, accent) = when (category) {
                SettingsCategory.EXPORT -> Icons.Default.Movie to LocalDirectorXColors.current.accentTertiary
                SettingsCategory.EDITING -> Icons.Default.Timeline to LocalDirectorXColors.current.accent
                SettingsCategory.AI_STORAGE -> Icons.Default.Psychology to LocalDirectorXColors.current.success
                SettingsCategory.APPEARANCE -> Icons.Default.Palette to LocalDirectorXColors.current.accentSecondary
                SettingsCategory.APP -> Icons.Default.Tune to LocalDirectorXColors.current.accentTertiary
                SettingsCategory.MEMBERSHIP -> Icons.Default.WorkspacePremium to LocalDirectorXColors.current.success
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 76.dp)
                    .testTag(
                        when (category) {
                            SettingsCategory.EXPORT -> DirectorXTestTags.SETTINGS_CATEGORY_EXPORT
                            SettingsCategory.EDITING -> DirectorXTestTags.SETTINGS_CATEGORY_EDITING
                            SettingsCategory.AI_STORAGE -> DirectorXTestTags.SETTINGS_CATEGORY_AI_STORAGE
                            SettingsCategory.APPEARANCE -> DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE
                            SettingsCategory.APP -> DirectorXTestTags.SETTINGS_CATEGORY_APP
                            SettingsCategory.MEMBERSHIP -> "settings_category_membership"
                        }
                    )
                    .clickable(role = Role.Button) { onSelect(category) },
                shape = RoundedCornerShape(LocalUiCustomization.current.navigationRadiusDp.dp),
                color = colors.panel,
                border = BorderStroke(1.dp, colors.cardStroke),
                tonalElevation = 0.dp,
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    Surface(
                        shape = RoundedCornerShape(Radius.md),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .size(44.dp)
                                .padding(10.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = title,
                            color = colors.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = description,
                            color = colors.subtext,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = colors.subtext
                    )
                }
                }
            }
        }
    }

@Composable
private fun SettingsAiModelRemovalConfirmDialog(
    target: SettingsAiModelRemovalTarget,
    storageLabel: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    val title = when (target) {
        SettingsAiModelRemovalTarget.WHISPER -> stringResource(R.string.ai_remove_whisper_title)
        SettingsAiModelRemovalTarget.SEGMENTATION -> stringResource(R.string.ai_remove_segmentation_title)
    }
    val body = when (target) {
        SettingsAiModelRemovalTarget.WHISPER -> stringResource(R.string.settings_remove_whisper_model_message, storageLabel)
        SettingsAiModelRemovalTarget.SEGMENTATION -> stringResource(R.string.settings_remove_segmentation_model_message, storageLabel)
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            DirectorXDialogIcon(
                icon = Icons.Default.Delete,
                accent = LocalDirectorXColors.current.danger
            )
        },
        title = {
            Text(
                text = title,
                color = LocalDirectorXColors.current.text,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = body,
                color = LocalDirectorXColors.current.subtext,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            DirectorXSecondaryButton(
                text = stringResource(R.string.ai_model_remove_confirm),
                onClick = onConfirm,
                icon = Icons.Default.Delete,
                contentColor = LocalDirectorXColors.current.danger
            )
        },
        dismissButton = {
            DirectorXSecondaryButton(
                text = stringResource(R.string.cancel),
                onClick = onDismissRequest
            )
        },
        containerColor = LocalDirectorXColors.current.panelHighest,
        titleContentColor = LocalDirectorXColors.current.text,
        textContentColor = LocalDirectorXColors.current.subtext,
        shape = RoundedCornerShape(Radius.xxl)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHero(
    settings: AppSettings,
    editorModeLabel: String,
    compact: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.settings_title),
                modifier = Modifier.weight(1f),
                color = LocalDirectorXColors.current.text,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            DirectorXChromeIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
                tint = LocalDirectorXColors.current.text,
                containerColor = Color.Transparent,
                borderColor = Color.Transparent,
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_BACK)
            )
        }

        if (!compact) {
            Text(
                stringResource(R.string.settings_subtitle),
                color = LocalDirectorXColors.current.subtext,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.assayflux_developer_credit),
                color = LocalDirectorXColors.current.subtext,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(top = if (compact) 4.dp else Spacing.lg),
            color = LocalDirectorXColors.current.cardStroke
        )

        if (!compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsOverviewStat(
                    icon = Icons.Default.Tune,
                    label = stringResource(R.string.settings_editor),
                    value = editorModeLabel,
                    accent = LocalDirectorXColors.current.accentTertiary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(56.dp)
                        .background(LocalDirectorXColors.current.cardStroke)
                )
                SettingsOverviewStat(
                    icon = Icons.Default.Schedule,
                    label = stringResource(R.string.settings_auto_save),
                    value = if (settings.autoSaveEnabled) "${settings.autoSaveIntervalSec}s" else stringResource(R.string.settings_off),
                    accent = LocalDirectorXColors.current.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsOverviewStat(
    icon: ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .semantics {
            contentDescription = "$label. $value"
        }
            .padding(horizontal = Spacing.md, vertical = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(24.dp)
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = accent,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = LocalDirectorXColors.current.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsFeedbackBanner(
    message: String,
    isError: Boolean = false,
    accentOverride: androidx.compose.ui.graphics.Color? = null,
    iconOverride: ImageVector? = null,
    onDismiss: (() -> Unit)? = null
) {
    val colors = LocalDirectorXColors.current
    val accent = accentOverride ?: if (isError) LocalDirectorXColors.current.danger else LocalDirectorXColors.current.success
    val icon = iconOverride ?: if (isError) Icons.Default.Error else Icons.Default.CheckCircle
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = colors.panelHighest,
        shape = RoundedCornerShape(Radius.md),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsTileIcon(icon = icon, accent = accent)
            Text(
                text = message,
                color = LocalDirectorXColors.current.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            onDismiss?.let { dismiss ->
                DirectorXChromeIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.close),
                    onClick = dismiss
                )
            }
        }
    }
}

@Composable
private fun SettingsDiagnosticExportRow(
    state: DiagnosticExportUiState,
    onExport: () -> Unit,
    onShare: (DiagnosticExportBundleUi) -> Unit
) {
    SettingsTile(
        icon = Icons.Default.ReportProblem,
        accent = LocalDirectorXColors.current.accent,
        label = stringResource(R.string.settings_diagnostic_export),
        description = stringResource(R.string.settings_diagnostic_export_description)
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            when {
                state.isExporting -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = LocalDirectorXColors.current.accent,
                            strokeWidth = 2.dp
                        )
                        SettingsStatusBadge(
                            text = stringResource(R.string.settings_diagnostic_exporting),
                            accent = LocalDirectorXColors.current.accent
                        )
                    }
                }
                state.bundle != null -> {
                    SettingsStatusBadge(
                        text = stringResource(R.string.settings_diagnostic_saved),
                        accent = LocalDirectorXColors.current.success
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_diagnostic_file_format,
                            state.bundle.fileName,
                            formatStorageBytes(state.bundle.sizeBytes)
                        ),
                        color = LocalDirectorXColors.current.subtext,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.widthIn(max = 190.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        DirectorXSecondaryButton(
                            text = stringResource(R.string.settings_diagnostic_share),
                            onClick = { onShare(state.bundle) },
                            icon = Icons.Default.Share,
                            contentColor = LocalDirectorXColors.current.success
                        )
                        DirectorXSecondaryButton(
                            text = stringResource(R.string.settings_diagnostic_rebuild),
                            onClick = onExport,
                            icon = Icons.Default.Refresh,
                            enabled = !state.isExporting,
                            contentColor = LocalDirectorXColors.current.accent
                        )
                    }
                }
                else -> {
                    DirectorXSecondaryButton(
                        text = stringResource(R.string.settings_diagnostic_export_action),
                        onClick = onExport,
                        icon = Icons.Default.Save,
                        contentColor = LocalDirectorXColors.current.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNotificationPermissionRow(
    context: Context,
    refreshKey: Int
) {
    val runtimePermissionRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val runtimePermissionGranted = remember(context, refreshKey) {
        !runtimePermissionRequired ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }
    val appNotificationsEnabled = remember(context, refreshKey) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val status = when {
        !runtimePermissionRequired -> NotificationPermissionSettingsStatus.NotRequired
        runtimePermissionGranted && appNotificationsEnabled -> NotificationPermissionSettingsStatus.Enabled
        else -> NotificationPermissionSettingsStatus.Off
    }
    val badgeText = stringResource(status.badgeResId)
    val description = stringResource(status.descriptionResId)
    val statusAccent = when (status) {
        NotificationPermissionSettingsStatus.Enabled -> LocalDirectorXColors.current.success
        NotificationPermissionSettingsStatus.Off -> LocalDirectorXColors.current.warning
        NotificationPermissionSettingsStatus.NotRequired -> LocalDirectorXColors.current.accent
    }

    SettingsTile(
        icon = if (status == NotificationPermissionSettingsStatus.Off) {
            Icons.Default.NotificationsOff
        } else {
            Icons.Default.NotificationsActive
        },
        accent = statusAccent,
        label = stringResource(R.string.settings_export_notifications_row),
        description = description,
        onClick = { openAppNotificationSettings(context) },
        semanticState = badgeText
    ) {
        SettingsStatusBadge(
            text = badgeText,
            accent = statusAccent
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = stringResource(R.string.settings_export_notifications_open),
            tint = LocalDirectorXColors.current.subtext,
            modifier = Modifier.size(18.dp)
        )
    }
}

private enum class NotificationPermissionSettingsStatus(
    val badgeResId: Int,
    val descriptionResId: Int,
) {
    Enabled(
        badgeResId = R.string.settings_export_notifications_enabled,
        descriptionResId = R.string.settings_export_notifications_enabled_description,
    ),
    Off(
        badgeResId = R.string.settings_export_notifications_off,
        descriptionResId = R.string.settings_export_notifications_off_description,
    ),
    NotRequired(
        badgeResId = R.string.settings_export_notifications_not_required,
        descriptionResId = R.string.settings_export_notifications_not_required_description,
    )
}

private fun openAppNotificationSettings(context: Context) {
    val notificationIntent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching {
        context.startActivity(notificationIntent)
    }.onFailure {
        val fallbackIntent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
        context.startActivity(fallbackIntent)
    }
}

@Composable
private fun SettingsStorageOverview(
    totalBytes: Long,
    whisperBytes: Long,
    segmentationBytes: Long
) {
    SettingsTile(
        icon = Icons.Default.Storage,
        accent = LocalDirectorXColors.current.accentTertiary,
        label = stringResource(R.string.settings_ai_storage_title),
        description = stringResource(
            R.string.settings_ai_storage_description,
            formatStorageBytes(whisperBytes),
            formatStorageBytes(segmentationBytes)
        )
    ) {
        SettingsStatusBadge(
            text = formatStorageBytes(totalBytes),
            accent = if (totalBytes > 0L) LocalDirectorXColors.current.accentTertiary else LocalDirectorXColors.current.overlay
        )
    }
}

private fun shareDiagnosticBundle(
    context: Context,
    bundle: DiagnosticExportBundleUi,
    onFailure: () -> Unit
) {
    val file = File(bundle.path)
    if (!file.isFile) {
        onFailure()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(
                shareIntent,
                context.getString(R.string.settings_diagnostic_share_chooser)
            )
        )
    }.onFailure { onFailure() }
}

@Composable
private fun SettingsAiModelRow(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String,
    stateLabel: String,
    storageLabel: String,
    canRemove: Boolean,
    networkAvailable: Boolean,
    isError: Boolean,
    isBusy: Boolean,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit
) {
    val effectiveDescription = if (!canRemove && !networkAvailable) {
        "$description ${stringResource(R.string.settings_model_offline_description)}"
    } else {
        description
    }
    SettingsTile(
        icon = icon,
        accent = accent,
        label = label,
        description = stringResource(
            R.string.settings_model_description_with_size,
            effectiveDescription,
            storageLabel,
        )
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = accent,
                        strokeWidth = 2.dp
                    )
                }
                SettingsStatusBadge(
                    text = stateLabel,
                    accent = when {
                        canRemove -> LocalDirectorXColors.current.success
                        isError -> LocalDirectorXColors.current.danger
                        isBusy -> LocalDirectorXColors.current.accent
                        else -> LocalDirectorXColors.current.overlayStrong
                    }
                )
            }
            DirectorXSecondaryButton(
                text = actionLabel,
                onClick = onAction,
                enabled = !isBusy && (canRemove || networkAvailable),
                contentColor = if (canRemove) LocalDirectorXColors.current.danger else accent,
                icon = actionIcon
            )
        }
    }
}

@Composable
private fun SettingsStatusBadge(
    text: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(Radius.sm),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f))
    ) {
        Text(
            text = text,
            color = accent,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WhisperModelState.displayLabel(): String = when (this) {
    WhisperModelState.READY -> stringResource(R.string.settings_model_installed)
    WhisperModelState.DOWNLOADING -> stringResource(R.string.settings_model_downloading)
    WhisperModelState.ERROR -> stringResource(R.string.settings_model_error)
    WhisperModelState.NOT_DOWNLOADED -> stringResource(R.string.settings_model_not_installed)
}

@Composable
private fun SegmentationModelState.displayLabel(): String = when (this) {
    SegmentationModelState.READY -> stringResource(R.string.settings_model_installed)
    SegmentationModelState.DOWNLOADING -> stringResource(R.string.settings_model_downloading)
    SegmentationModelState.ERROR -> stringResource(R.string.settings_model_error)
    SegmentationModelState.NOT_DOWNLOADED -> stringResource(R.string.settings_model_not_installed)
}

@Composable
internal fun AppearanceMode.displayLabel(): String = when (this) {
    AppearanceMode.PRIMARY_BRAND -> "Primary Brand"
    AppearanceMode.MIDNIGHT_CINEMA -> "Midnight Cinema"
    AppearanceMode.FOREST_ATELIER -> "Forest Atelier"
    AppearanceMode.BURGUNDY_EDITORIAL -> "Burgundy Editorial"
    AppearanceMode.OCEAN_STUDIO -> "Ocean Studio"
    AppearanceMode.GRAPHITE_LUXE -> "Graphite Luxe"
    AppearanceMode.SANDSTONE -> "Sandstone"
    AppearanceMode.LAVENDER_FILM -> "Lavender Film"
    AppearanceMode.COPPER_STUDIO -> "Copper Studio"
    AppearanceMode.ARCTIC_MINIMAL -> "Arctic Minimal"
    AppearanceMode.HIGH_CONTRAST -> "High Contrast Light"
    AppearanceMode.HIGH_CONTRAST_DARK -> "High Contrast Dark"
    AppearanceMode.DARK -> "Primary Brand (legacy)"
}

@Composable
private fun modelStorageLabel(bytes: Long, downloadSize: String): String {
    return if (bytes > 0L) {
        stringResource(R.string.settings_installed_size_format, formatStorageBytes(bytes))
    } else {
        stringResource(R.string.settings_download_size_format, downloadSize)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val layoutScale = customization.overallScalePercent / 100f *
        customization.spacingScalePercent / 100f *
        when (customization.density) {
            com.directorx.editor.engine.UiDensity.COMPACT -> 0.9f
            com.directorx.editor.engine.UiDensity.STANDARD -> 1f
            com.directorx.editor.engine.UiDensity.SPACIOUS -> 1.1f
        }
    val cardPaddingScale = customization.cardPaddingScalePercent / 100f
    val sectionShape = RoundedCornerShape(customization.cardRadiusDp.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp * layoutScale, vertical = 10.dp * layoutScale)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(customizationShadowElevation(), sectionShape)
                .background(
                    color = colors.panel.copy(alpha = 0.72f),
                    shape = sectionShape
                )
                .border(
                    width = 1.dp,
                    color = colors.cardStroke.copy(alpha = 0.88f),
                    shape = sectionShape
                )
                .padding(
                    horizontal = Spacing.md * layoutScale * cardPaddingScale,
                    vertical = Spacing.md * layoutScale * cardPaddingScale
                )
        ) {
            Text(
                text = title,
                color = colors.text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            description?.let {
                Text(
                    text = it,
                    color = colors.subtext,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 3.dp, bottom = Spacing.xs)
                )
            }
            Column(
                // Keep the content's measured height synchronous with its children. The
                // page-level scroll viewport must receive the full height of long
                // settings sections immediately, including Appearance controls.
                modifier = Modifier,
                content = content
            )
        }
    }
}

@Composable
private fun SettingsDropdown(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String? = null,
    value: String,
    options: List<String>,
    onSelected: (Int) -> Unit
) {
    val colors = LocalDirectorXColors.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        SettingsTile(
            icon = icon,
            accent = accent,
            label = label,
            description = description,
            onClick = { expanded = true }
        ) {
            Text(value, color = colors.subtext, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Default.ArrowDropDown,
                stringResource(R.string.cd_dropdown),
                tint = colors.subtext,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.panelHighest
        ) {
            options.forEachIndexed { idx, opt ->
                DropdownMenuItem(
                    text = { Text(opt, style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = if (opt == value) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = LocalDirectorXColors.current.accentTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = { onSelected(idx); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun SettingsToggle(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String,
    checked: Boolean,
    onChanged: (Boolean) -> Unit
) {
    SettingsSwitchTile(icon, accent, label, description, checked, onChanged)
}

@Composable
private fun SettingsSwitch(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String,
    checked: Boolean,
    onChanged: (Boolean) -> Unit
) {
    SettingsSwitchTile(icon, accent, label, description, checked, onChanged)
}

@Composable
private fun SettingsSlider(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String? = null,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChanged: (Float) -> Unit
) {
    // Hold a local in-flight slider value so the thumb tracks the drag smoothly without
    // calling the ViewModel (and writing to DataStore) on every tick of the gesture.
    // Only commit the final value on drag end. `value` (the canonical settings value)
    // is the key on remember so external changes still propagate.
    var localValue by remember(value) { mutableStateOf(value) }
    Column {
        Column(modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    SettingsTileIcon(icon = icon, accent = accent)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            label,
                            color = LocalDirectorXColors.current.text,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        description?.let {
                            Text(
                                it,
                                color = LocalDirectorXColors.current.subtext,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    valueLabel,
                    color = accent,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Slider(
                value = localValue,
                onValueChange = { localValue = it },
                onValueChangeFinished = { onChanged(localValue) },
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = LocalDirectorXColors.current.surface
                )
            )
        }
    }
}

@Composable
private fun SettingsInfo(
    icon: ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color
) {
    SettingsTile(
        icon = icon,
        accent = accent,
        label = label
    ) {
        Text(
            text = value,
            color = LocalDirectorXColors.current.subtext,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String,
    actionLabel: String,
    actionIcon: ImageVector = Icons.Default.ChevronRight,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    SettingsTile(
        icon = icon,
        accent = accent,
        label = label,
        description = description,
        onClick = onClick.takeIf { enabled },
        modifier = modifier
    ) {
        Text(
            text = actionLabel,
            color = if (enabled) accent else LocalDirectorXColors.current.disabledText,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = actionIcon,
            contentDescription = null,
            tint = if (enabled) accent else LocalDirectorXColors.current.disabledText,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsChoiceHeader(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String
) {
    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        SettingsTileIcon(icon = icon, accent = accent)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label,
                color = LocalDirectorXColors.current.text,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                description,
                color = LocalDirectorXColors.current.subtext,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSwitchTile(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String,
    checked: Boolean,
    onChanged: (Boolean) -> Unit
) {
    val switchState = stringResource(if (checked) R.string.settings_on else R.string.settings_off)

    SettingsTile(
        icon = icon,
        accent = accent,
        label = label,
        description = description,
        onClick = { onChanged(!checked) },
        role = Role.Switch,
        semanticState = switchState
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.clearAndSetSemantics { },
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent.copy(alpha = 0.8f),
                checkedThumbColor = LocalDirectorXColors.current.onAccent,
                uncheckedTrackColor = LocalDirectorXColors.current.surface,
                uncheckedThumbColor = LocalDirectorXColors.current.subtext
            )
        )
    }
}

@Composable
private fun SettingsTile(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    label: String,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    role: Role = Role.Button,
    semanticState: String? = null,
    trailing: @Composable RowScope.() -> Unit
) {
    val colors = LocalDirectorXColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val tileContainer by animateColorAsState(
        targetValue = if (onClick != null && pressed) {
            colors.panelHighest.copy(alpha = if (colors.highContrast) 1f else 0.88f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = Motion.DurationFast, easing = Motion.StandardEasing),
        label = "settingsTileContainer"
    )
    val tileScale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.992f else 1f,
        animationSpec = Motion.fast(),
        label = "settingsTileScale"
    )
    Surface(
        modifier = Modifier.graphicsLayer {
            scaleX = tileScale
            scaleY = tileScale
        },
        color = tileContainer,
        shape = RoundedCornerShape(0.dp)
    ) {
        Column {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(modifier)
                    .defaultMinSize(minHeight = 60.dp)
                    .then(
                        if (onClick != null) {
                            Modifier.clickable(
                                interactionSource = interactionSource,
                                indication = LocalIndication.current,
                                role = role,
                                onClick = onClick
                            )
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (semanticState != null) {
                            Modifier.semantics { stateDescription = semanticState }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = Spacing.xs, vertical = 10.dp),
            ) {
                val compactTextLayout = maxWidth < 400.dp && description != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsTileIcon(icon = icon, accent = accent)
                    if (compactTextLayout) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    color = colors.text,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    content = trailing,
                                )
                            }
                            Text(
                                text = requireNotNull(description),
                                color = colors.subtext,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        SettingsTileText(
                            label = label,
                            description = description,
                            modifier = Modifier.weight(1f),
                            colors = colors,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            content = trailing,
                        )
                    }
                }
            }
            HorizontalDivider(
                color = colors.cardStroke.copy(alpha = if (colors.highContrast) 1f else 0.78f)
            )
        }
    }
}

@Composable
private fun SettingsTileText(
    label: String,
    description: String?,
    modifier: Modifier,
    colors: com.directorx.editor.ui.theme.DirectorXSemanticColors
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            label,
            color = colors.text,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        description?.let {
            Text(
                it,
                color = colors.subtext,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsTileIcon(
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Labels for the privacy-dashboard row actions, resolved once per composition. */
@Composable
private fun privacyDashboardActionLabels(): PrivacyDashboardActionLabels =
    PrivacyDashboardActionLabels(
        exportDiagnostics = stringResource(R.string.privacy_dashboard_action_export_diagnostics),
        removeWhisperModel = stringResource(R.string.privacy_dashboard_action_remove_whisper),
        removeSegmentationModel = stringResource(R.string.privacy_dashboard_action_remove_segmentation),
        turnOff = stringResource(R.string.privacy_dashboard_action_turn_off),
    )

private data class PrivacyDashboardActionLabels(
    val exportDiagnostics: String,
    val removeWhisperModel: String,
    val removeSegmentationModel: String,
    val turnOff: String,
)

/**
 * The actions the Settings privacy dashboard can genuinely run. A category
 * absent from this mapping renders no button at all — the row states where its
 * control lives instead of offering one that does nothing.
 */
private fun privacyDashboardActions(
    entry: PrivacyDashboard.DashboardEntry,
    canRemoveWhisperModel: Boolean,
    canRemoveSegmentationModel: Boolean,
    mediaPipeConsentGranted: Boolean,
    updateCheckEnabled: Boolean,
    onExportDiagnostics: () -> Unit,
    onRemoveWhisperModel: () -> Unit,
    onRemoveSegmentationModel: () -> Unit,
    onRevokeMediaPipeConsent: () -> Unit,
    onDisableUpdateCheck: () -> Unit,
    labels: PrivacyDashboardActionLabels,
): List<PrivacyDashboardAction> = when (entry.category) {
    PrivacyDashboard.Category.SETTINGS_RESET_REPORTS,
    PrivacyDashboard.Category.DIAGNOSTIC_LOGS,
    PrivacyDashboard.Category.CRASH_RECORDS,
    PrivacyDashboard.Category.PROCESS_EXIT_HISTORY ->
        listOf(PrivacyDashboardAction(labels.exportDiagnostics, onExportDiagnostics))

    PrivacyDashboard.Category.ML_MODELS -> buildList {
        if (canRemoveWhisperModel) {
            add(PrivacyDashboardAction(labels.removeWhisperModel, onRemoveWhisperModel))
        }
        if (canRemoveSegmentationModel) {
            add(PrivacyDashboardAction(labels.removeSegmentationModel, onRemoveSegmentationModel))
        }
    }

    PrivacyDashboard.Category.MEDIAPIPE_METRICS ->
        if (mediaPipeConsentGranted) {
            listOf(PrivacyDashboardAction(labels.turnOff, onRevokeMediaPipeConsent))
        } else {
            emptyList()
        }

    PrivacyDashboard.Category.UPDATE_CHECK ->
        if (updateCheckEnabled) {
            listOf(PrivacyDashboardAction(labels.turnOff, onDisableUpdateCheck))
        } else {
            emptyList()
        }

    else -> emptyList()
}
