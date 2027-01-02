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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import com.directorx.editor.engine.Siglip2RuntimeInstaller
import com.directorx.editor.engine.Siglip2ModelPackageManager
import com.directorx.editor.engine.segmentation.SegmentationModelState
import com.directorx.editor.engine.TapSegmentModelState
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
    EXPORT, EDITING, AI_STORAGE, APPEARANCE, APP, MEMBERSHIP, PRIVACY, THIRD_PARTY, DIAGNOSTICS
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
    val diagnosticExport by viewModel.diagnosticExport.collectAsStateWithLifecycle()
    val settingsResetNotice by viewModel.settingsResetNotice.collectAsStateWithLifecycle()
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val whisperModelState by viewModel.whisperModelState.collectAsStateWithLifecycle()
    val segmentationModelState by viewModel.segmentationModelState.collectAsStateWithLifecycle()
    val tapSegmentModelState by viewModel.tapSegmentModelState.collectAsStateWithLifecycle()
    // Bundled-model verification walks model manifests and payload files. Keep that
    // filesystem work off the main thread: Settings recomposes frequently while
    // scrolling, and repeating it synchronously can stall Compose for tens of seconds.
    val offlineTtsReady by produceState(initialValue = false, viewModel) {
        value = withContext(Dispatchers.IO) {
            runCatching { viewModel.isOfflineTtsModelInstalled() }.getOrDefault(false)
        }
    }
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

    var notificationStatusRefreshKey by remember { mutableIntStateOf(0) }

    val projectStorage by viewModel.projectStorage.collectAsStateWithLifecycle()
    val optionalModelPackages by viewModel.optionalModelPackages.collectAsStateWithLifecycle()
    val graniteEditModelInstalled by viewModel.graniteEditModelInstalled.collectAsStateWithLifecycle()
    val graniteTtmModelInstalled by viewModel.graniteTtmModelInstalled.collectAsStateWithLifecycle()
    val siglip2Runtime by viewModel.siglip2RuntimeState.collectAsStateWithLifecycle()
    val siglip2Model by viewModel.siglip2ModelPackageState.collectAsStateWithLifecycle()
    var showSiglip2LicenseDialog by remember { mutableStateOf(false) }
    var acceptSiglip2License by remember { mutableStateOf(false) }
    var showSiglip2ModelDownloadDialog by remember { mutableStateOf(false) }
    var pendingGraniteTtmModelUri by remember { mutableStateOf<Uri?>(null) }
    val graniteTtmModelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingGraniteTtmModelUri = uri
    }
    val graniteTtmManifestPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { manifestUri ->
        val modelUri = pendingGraniteTtmModelUri
        if (modelUri != null && manifestUri != null) viewModel.importGraniteTtmModel(modelUri, manifestUri)
        pendingGraniteTtmModelUri = null
    }
    val graniteModelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importGraniteEditModel)
    }
    var pendingOptionalModelAction by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(Unit) {
        viewModel.refreshProjectStorage()
    }
    LaunchedEffect(selectedCategory) {
        if (selectedCategory == SettingsCategory.AI_STORAGE) {
            viewModel.refreshOptionalModelPackages()
            viewModel.refreshGraniteEditModel()
            viewModel.refreshGraniteTtmModel()
            viewModel.refreshSiglip2()
        }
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
        SettingsSection(
            title = "Screen orientation",
            description = "Director X opens in portrait. Enable landscape only when you want to rotate the app."
        ) {
            SettingsToggle(
                icon = Icons.Default.ScreenRotation,
                accent = LocalDirectorXColors.current.accent,
                label = "Portrait lock",
                description = "Enabled by default. Turn it off to allow landscape rotation.",
                checked = !settings.allowLandscapeMode,
                onChanged = { viewModel.setAllowLandscapeMode(!it) }
            )
        }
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
        // All core model payloads are shipped with the app and installed locally.
        SettingsSection(
            title = stringResource(R.string.settings_ai_models),
            description = stringResource(R.string.settings_ai_models_description)
        ) {
            SettingsTile(
                icon = Icons.Default.RecordVoiceOver,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_whisper_model),
                description = stringResource(R.string.settings_model_bundled_description)
            ) {
                val ready = whisperModelState == WhisperModelState.READY
                SettingsStatusBadge(
                    text = stringResource(if (ready) R.string.settings_model_bundled_ready else R.string.settings_model_preparing),
                    accent = if (ready) LocalDirectorXColors.current.success else LocalDirectorXColors.current.warning
                )
            }
            SettingsTile(
                icon = Icons.Default.PersonOff,
                accent = LocalDirectorXColors.current.success,
                label = stringResource(R.string.settings_segmentation_model),
                description = stringResource(R.string.settings_model_bundled_description)
            ) {
                val ready = segmentationModelState == SegmentationModelState.READY
                SettingsStatusBadge(
                    text = stringResource(if (ready) R.string.settings_model_bundled_ready else R.string.settings_model_preparing),
                    accent = if (ready) LocalDirectorXColors.current.success else LocalDirectorXColors.current.warning
                )
            }
            SettingsTile(
                icon = Icons.Default.TouchApp,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = stringResource(R.string.settings_sam21_model),
                description = stringResource(R.string.settings_model_bundled_description)
            ) {
                val ready = tapSegmentModelState == TapSegmentModelState.READY
                SettingsStatusBadge(
                    text = stringResource(if (ready) R.string.settings_model_bundled_ready else R.string.settings_model_preparing),
                    accent = if (ready) LocalDirectorXColors.current.success else LocalDirectorXColors.current.warning
                )
            }
            SettingsTile(
                icon = Icons.Default.Mic,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_tts_models),
                description = stringResource(R.string.settings_model_bundled_description)
            ) {
                SettingsStatusBadge(
                    text = stringResource(if (offlineTtsReady) R.string.settings_model_bundled_ready else R.string.settings_model_preparing),
                    accent = if (offlineTtsReady) LocalDirectorXColors.current.success else LocalDirectorXColors.current.warning
                )
            }
            SettingsTile(
                icon = Icons.Default.GraphicEq,
                accent = LocalDirectorXColors.current.success,
                label = "DeepFilterNet 3 · Noise reduction",
                description = "Bundled native runtime dependency and model; no separate model download required."
            ) {
                SettingsStatusBadge(
                    text = stringResource(R.string.settings_model_bundled_ready),
                    accent = LocalDirectorXColors.current.success
                )
            }
        }
        SettingsSection(
            title = "Optional AI model packages",
            description = "These models are not included in the base app bundle. Download only the tools you want; every package is checksum-verified before use."
        ) {
            SettingsToggle(
                icon = Icons.Default.AutoAwesome,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = stringResource(R.string.settings_optional_ai_model_downloads),
                description = stringResource(R.string.settings_optional_ai_model_downloads_description),
                checked = settings.optionalAiModelDownloadsEnabled,
                onChanged = viewModel::setOptionalAiModelDownloadsEnabled
            )
            SettingsToggle(
                icon = Icons.Default.Wifi,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = "Wi-Fi only model downloads",
                description = "Avoid downloading large model packages over metered mobile data.",
                checked = settings.aiModelWifiOnly,
                onChanged = viewModel::setAiModelWifiOnly
            )
            val activeModelDownloads = optionalModelPackages.filter { it.downloading }
            val queueDownloadCount = activeModelDownloads.size + if (siglip2Model.downloading || siglip2Model.queued) 1 else 0
            if (queueDownloadCount > 0) {
                val queueDownloadedBytes = activeModelDownloads.sumOf { it.downloadedBytes } +
                    if (siglip2Model.downloading || siglip2Model.queued) siglip2Model.downloadedBytes else 0L
                val queueTotalBytes = activeModelDownloads.sumOf { it.totalBytes.coerceAtLeast(0L) } +
                    if (siglip2Model.downloading || siglip2Model.queued) siglip2Model.totalBytes.coerceAtLeast(0L) else 0L
                SettingsTile(
                    icon = Icons.Default.Download,
                    accent = LocalDirectorXColors.current.accent,
                    label = stringResource(R.string.settings_ai_download_queue_label, queueDownloadCount),
                    description = stringResource(R.string.settings_ai_download_queue_description, formatStorageBytes(queueDownloadedBytes), formatStorageBytes(queueTotalBytes))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        LinearProgressIndicator(
                            progress = {
                                if (queueTotalBytes > 0L) {
                                    (queueDownloadedBytes.toFloat() / queueTotalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                            },
                            modifier = Modifier.widthIn(min = 110.dp, max = 180.dp),
                            color = LocalDirectorXColors.current.accent
                        )
                        Text(
                            stringResource(R.string.settings_ai_download_queue_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalDirectorXColors.current.subtext
                        )
                        TextButton(onClick = {
                            activeModelDownloads.forEach { viewModel.cancelOptionalModelDownload(it.id) }
                            if (siglip2Model.downloading || siglip2Model.queued) {
                                viewModel.cancelSiglip2ModelDownload()
                            }
                        }) {
                            Text(stringResource(R.string.settings_ai_download_queue_cancel_all))
                        }
                    }
                }
            }
            optionalModelPackages.forEach { model ->
                SettingsTile(
                    icon = when (model.id) {
                        "lama" -> Icons.Default.AutoFixHigh
                        "udnie" -> Icons.Default.Palette
                        "rife" -> Icons.Default.SlowMotionVideo
                        "upscale" -> Icons.Default.HighQuality
                        else -> Icons.Default.Portrait
                    },
                    accent = when {
                        model.ready -> LocalDirectorXColors.current.success
                        model.error -> LocalDirectorXColors.current.danger
                        else -> LocalDirectorXColors.current.accentTertiary
                    },
                    label = model.name,
                    description = "${model.description} · Download ${formatStorageBytes(model.expectedBytes)}"
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = when (model.workState) {
                                "ENQUEUED", "BLOCKED" -> stringResource(R.string.settings_ai_package_queued)
                                "RUNNING" -> stringResource(R.string.settings_ai_package_downloading, (model.progress * 100).toInt(), formatStorageBytes(model.downloadedBytes), formatStorageBytes(model.totalBytes))
                                "FAILED" -> stringResource(R.string.settings_ai_package_failed)
                                "CANCELLED" -> stringResource(R.string.settings_ai_package_cancelled)
                                "SUCCEEDED" -> if (model.ready) stringResource(R.string.settings_ai_package_verified, formatStorageBytes(model.installedBytes)) else stringResource(R.string.settings_ai_package_checking)
                                else -> if (model.ready) stringResource(R.string.settings_ai_package_verified, formatStorageBytes(model.installedBytes)) else stringResource(R.string.settings_ai_package_not_installed)
                            },
                            color = when {
                                model.ready -> LocalDirectorXColors.current.success
                                model.error -> LocalDirectorXColors.current.danger
                                else -> LocalDirectorXColors.current.subtext
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (model.workState == "ENQUEUED" || model.workState == "BLOCKED") {
                            Text(
                                stringResource(R.string.settings_ai_package_queued),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalDirectorXColors.current.subtext,
                            )
                            TextButton(onClick = { viewModel.cancelOptionalModelDownload(model.id) }) {
                                Text(stringResource(R.string.settings_ai_package_cancel))
                            }
                        } else if (model.downloading) {
                            model.currentFileName?.takeIf { it.isNotBlank() }?.let { fileName ->
                                Text(fileName, style = MaterialTheme.typography.labelSmall, color = LocalDirectorXColors.current.subtext)
                            }
                            LinearProgressIndicator(
                                progress = { model.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.widthIn(min = 88.dp, max = 132.dp),
                                color = LocalDirectorXColors.current.accent
                            )
                            if (model.speedBytesPerSecond > 0L) {
                                Text(
                                    text = if (model.etaSeconds >= 0L) stringResource(R.string.settings_ai_package_speed_eta, formatStorageBytes(model.speedBytesPerSecond), model.etaSeconds) else stringResource(R.string.settings_ai_package_speed_estimating, formatStorageBytes(model.speedBytesPerSecond)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalDirectorXColors.current.subtext,
                                )
                            }
                            TextButton(onClick = { viewModel.cancelOptionalModelDownload(model.id) }) {
                                Text(stringResource(R.string.settings_ai_package_cancel))
                            }
                        } else if (model.ready) {
                            TextButton(onClick = { pendingOptionalModelAction = model.id to true }) {
                                Text(stringResource(R.string.settings_ai_package_remove))
                            }
                        } else if (settings.optionalAiModelDownloadsEnabled) {
                            TextButton(onClick = { pendingOptionalModelAction = model.id to false }) {
                                Text(if (model.error) stringResource(R.string.settings_ai_package_retry) else stringResource(R.string.settings_ai_package_download))
                            }
                        } else {
                            Text(
                                stringResource(R.string.settings_optional_ai_downloads_disabled_hint),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
            SettingsTile(
                icon = Icons.Default.RecordVoiceOver,
                accent = LocalDirectorXColors.current.warning,
                label = "Whisper Tiny English",
                description = "English transcription is already supported by the bundled multilingual Whisper model. The separate tiny.en payload is intentionally not duplicated or downloaded."
            ) {
                SettingsStatusBadge(text = "Covered by bundled Whisper", accent = LocalDirectorXColors.current.success)
            }
            SettingsTile(
                icon = Icons.Default.Visibility,
                accent = when {
                    siglip2Runtime.modelValidated -> LocalDirectorXColors.current.success
                    siglip2Model.downloading || siglip2Model.queued || siglip2Runtime.installing -> LocalDirectorXColors.current.accent
                    siglip2Model.errorMessage != null || siglip2Runtime.errorMessage != null -> LocalDirectorXColors.current.danger
                    else -> LocalDirectorXColors.current.warning
                },
                label = stringResource(R.string.siglip2_settings_label),
                description = stringResource(R.string.siglip2_settings_description)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    val siglip2Status = when {
                        siglip2Runtime.installing -> siglip2Runtime.status
                        !siglip2Runtime.deviceSupported -> stringResource(R.string.siglip2_status_unsupported_device)
                        !siglip2Runtime.installed -> stringResource(R.string.siglip2_status_runtime_not_installed)
                        !siglip2Runtime.providerReady -> stringResource(R.string.siglip2_status_provider_unavailable)
                        siglip2Model.queued -> stringResource(R.string.settings_ai_package_queued)
                        siglip2Model.downloading -> stringResource(R.string.siglip2_status_downloading_model, (siglip2Model.progress * 100).toInt())
                        !siglip2Model.installed -> stringResource(R.string.siglip2_status_model_not_installed)
                        siglip2Runtime.modelValidated -> stringResource(R.string.siglip2_status_inference_passed)
                        else -> stringResource(R.string.siglip2_status_validation_required)
                    }
                    SettingsStatusBadge(
                        text = siglip2Status,
                        accent = when {
                            siglip2Runtime.modelValidated -> LocalDirectorXColors.current.success
                            siglip2Runtime.installing || siglip2Model.downloading || siglip2Model.queued -> LocalDirectorXColors.current.accent
                            siglip2Runtime.errorMessage != null || siglip2Model.errorMessage != null -> LocalDirectorXColors.current.danger
                            else -> LocalDirectorXColors.current.warning
                        }
                    )
                    (siglip2Model.errorMessage ?: siglip2Runtime.errorMessage)?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalDirectorXColors.current.danger,
                        )
                    }
                    if (siglip2Runtime.installing) {
                        LinearProgressIndicator(
                            progress = { siglip2Runtime.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.widthIn(min = 112.dp, max = 144.dp),
                            color = LocalDirectorXColors.current.accent
                        )
                        if (siglip2Runtime.requiresConfirmation) {
                            TextButton(onClick = {
                                context.findSettingsActivityForLanguageChange()?.let { activity ->
                                    viewModel.confirmSiglip2RuntimeInstall(
                                        activity = activity,
                                        optionalDownloadsEnabled = settings.optionalAiModelDownloadsEnabled,
                                        wifiOnly = settings.aiModelWifiOnly,
                                    )
                                }
                            }) { Text(stringResource(R.string.siglip2_confirm_play)) }
                        }
                        TextButton(onClick = viewModel::cancelSiglip2RuntimeInstall) { Text(stringResource(R.string.siglip2_cancel_runtime_install)) }
                    } else if (siglip2Model.queued) {
                        Text(stringResource(R.string.settings_ai_package_queued), style = MaterialTheme.typography.labelSmall, color = LocalDirectorXColors.current.subtext)
                        TextButton(onClick = viewModel::cancelSiglip2ModelDownload) { Text(stringResource(R.string.siglip2_cancel_download)) }
                    } else if (siglip2Model.downloading) {
                        LinearProgressIndicator(
                            progress = { siglip2Model.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.widthIn(min = 112.dp, max = 144.dp),
                            color = LocalDirectorXColors.current.accent
                        )
                        Text(
                            text = "${formatStorageBytes(siglip2Model.downloadedBytes)} / ${formatStorageBytes(siglip2Model.totalBytes)}" +
                                if (siglip2Model.speedBytesPerSecond > 0L) {
                                    " · ${formatStorageBytes(siglip2Model.speedBytesPerSecond)}/s" +
                                        if (siglip2Model.etaSeconds >= 0L) " · ${siglip2Model.etaSeconds}s left" else ""
                                } else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalDirectorXColors.current.subtext,
                        )
                        TextButton(onClick = viewModel::cancelSiglip2ModelDownload) { Text(stringResource(R.string.siglip2_cancel_download)) }
                    } else if (!siglip2Runtime.deviceSupported) {
                        Text(stringResource(R.string.siglip2_requirement), style = MaterialTheme.typography.labelSmall)
                    } else if (!settings.optionalAiModelDownloadsEnabled &&
                        (!siglip2Runtime.installed || !siglip2Model.installed)
                    ) {
                        Text(
                            stringResource(R.string.settings_optional_ai_downloads_disabled_hint),
                            style = MaterialTheme.typography.labelSmall
                        )
                    } else if (!siglip2Runtime.installed) {
                        TextButton(onClick = {
                            if (viewModel.isSiglip2RuntimeLicenseAccepted()) viewModel.installSiglip2Runtime()
                            else showSiglip2LicenseDialog = true
                        }) { Text(stringResource(R.string.siglip2_install_runtime)) }
                    } else if (!siglip2Runtime.providerReady) {
                        TextButton(onClick = viewModel::refreshSiglip2) { Text(stringResource(R.string.siglip2_check_provider)) }
                    } else if (!siglip2Model.installed) {
                        TextButton(onClick = { showSiglip2ModelDownloadDialog = true }) { Text(stringResource(R.string.siglip2_download_model_button)) }
                    } else if (!siglip2Runtime.modelValidated) {
                        TextButton(onClick = viewModel::validateSiglip2Model) { Text(stringResource(R.string.siglip2_run_inference_test)) }
                    } else {
                        Text(stringResource(R.string.siglip2_inference_validated), style = MaterialTheme.typography.labelSmall)
                    }
                    if (siglip2Model.installed && !siglip2Model.downloading && !siglip2Model.queued) {
                        TextButton(onClick = viewModel::removeSiglip2Model) { Text(stringResource(R.string.siglip2_remove_model, formatStorageBytes(siglip2Model.installedBytes))) }
                    }
                    if (siglip2Runtime.installed && !siglip2Runtime.installing && !siglip2Model.downloading && !siglip2Model.queued) {
                        TextButton(onClick = viewModel::uninstallSiglip2Runtime) { Text(stringResource(R.string.siglip2_remove_runtime)) }
                    }
                    (siglip2Runtime.errorMessage ?: siglip2Model.errorMessage)?.let { message ->
                        Text(message, color = LocalDirectorXColors.current.danger, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (showSiglip2LicenseDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showSiglip2LicenseDialog = false
                        acceptSiglip2License = false
                    },
                    title = { Text(stringResource(R.string.siglip2_license_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text(stringResource(R.string.siglip2_license_description))
                            TextButton(onClick = { uriHandler.openUri(Siglip2RuntimeInstaller.QUALCOMM_LICENSE_URL) }) {
                                Text(stringResource(R.string.siglip2_license_read))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = acceptSiglip2License,
                                    onCheckedChange = { acceptSiglip2License = it }
                                )
                                Text(stringResource(R.string.siglip2_license_acceptance))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = acceptSiglip2License,
                            onClick = {
                                showSiglip2LicenseDialog = false
                                acceptSiglip2License = false
                                viewModel.acceptSiglip2RuntimeLicenseAndInstall()
                            }
                        ) { Text(stringResource(R.string.siglip2_accept_install)) }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            showSiglip2LicenseDialog = false
                            acceptSiglip2License = false
                        }) { Text(stringResource(R.string.siglip2_not_now)) }
                    }
                )
            }
            if (showSiglip2ModelDownloadDialog) {
                AlertDialog(
                    onDismissRequest = { showSiglip2ModelDownloadDialog = false },
                    title = { Text(stringResource(R.string.siglip2_download_title)) },
                    text = {
                        Text(
                            stringResource(
                                R.string.siglip2_download_details,
                                formatStorageBytes(1_414_031_413L),
                                formatStorageBytes(Siglip2ModelPackageManager.INSTALLED_BYTES),
                                formatStorageBytes(3_500_000_000L),
                                stringResource(
                                    if (settings.aiModelWifiOnly) R.string.siglip2_download_policy_wifi
                                    else R.string.siglip2_download_policy_metered
                                )
                            )
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showSiglip2ModelDownloadDialog = false
                            viewModel.downloadSiglip2Model()
                        }) { Text(stringResource(R.string.siglip2_confirm_download)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSiglip2ModelDownloadDialog = false }) { Text(stringResource(R.string.siglip2_not_now)) }
                    }
                )
            }
            SettingsTile(
                icon = Icons.Default.Psychology,
                accent = if (graniteEditModelInstalled) LocalDirectorXColors.current.success else LocalDirectorXColors.current.accentTertiary,
                label = "Granite 3.3 2B Instruct",
                description = "Optional 1.55 GB GGUF · local import only · SHA-256 verified before use. Allow roughly 1.6 GB free for safe staging; inference may need about 2.2 GB peak memory."
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SettingsStatusBadge(
                        text = if (graniteEditModelInstalled) "Installed · verified" else "Not installed",
                        accent = if (graniteEditModelInstalled) LocalDirectorXColors.current.success else LocalDirectorXColors.current.subtext
                    )
                    if (graniteEditModelInstalled) {
                        TextButton(onClick = viewModel::removeGraniteEditModel) { Text("Remove") }
                    } else {
                        TextButton(onClick = {
                            graniteModelPicker.launch(arrayOf("application/octet-stream", "application/x-gguf", "*/*"))
                        }) { Text("Import model") }
                    }
                }
            }
            SettingsTile(
                icon = Icons.Default.Insights,
                accent = if (graniteTtmModelInstalled) LocalDirectorXColors.current.success else LocalDirectorXColors.current.accentTertiary,
                label = "Granite TTM-R2 · Resource forecasting",
                description = "Optional owner-supplied ONNX + manifest import. Both files are validated against the pinned IBM revision and digest. No automatic download or base-AAB packaging; forecasting is advisory only."
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SettingsStatusBadge(
                        text = if (graniteTtmModelInstalled) "Installed · verified" else "Not installed",
                        accent = if (graniteTtmModelInstalled) LocalDirectorXColors.current.success else LocalDirectorXColors.current.subtext
                    )
                    if (graniteTtmModelInstalled) {
                        TextButton(onClick = viewModel::removeGraniteTtmModel) { Text("Remove") }
                    } else {
                        TextButton(onClick = {
                            pendingGraniteTtmModelUri = null
                            graniteTtmModelPicker.launch(arrayOf("application/octet-stream", "application/onnx", "*/*"))
                        }) { Text("Choose ONNX") }
                        TextButton(
                            enabled = pendingGraniteTtmModelUri != null,
                            onClick = { graniteTtmManifestPicker.launch(arrayOf("application/json", "*/*")) }
                        ) { Text("Choose manifest") }
                    }
                }
            }
        }
        pendingOptionalModelAction?.let { (modelId, remove) ->
            val model = optionalModelPackages.firstOrNull { it.id == modelId }
            if (model != null) {
                // ModelDownloadManager streams into one resumable sibling partial
                // and atomically renames it; it does not need a second full model copy.
                // Keep the same 16 MiB safety headroom used by its storage preflight.
                val requiredFreeBytes = model.expectedBytes + 16L * 1024L * 1024L
                AlertDialog(
                    onDismissRequest = { pendingOptionalModelAction = null },
                    title = { Text(if (remove) "Remove ${model.name}?" else "Download ${model.name}?") },
                    text = {
                        Text(
                            if (remove) {
                                "This removes only the optional model file. Project media and built-in models are not affected. Installed size: ${formatStorageBytes(model.installedBytes)}."
                            } else {
                                "Download size: ${formatStorageBytes(model.expectedBytes)}. Allow approximately ${formatStorageBytes(requiredFreeBytes)} free, including a 16 MiB safety margin. Resuming an existing partial download can reduce the remaining space required. Licence: ${model.licenseSummary}. The model will not be enabled until its checksum is verified. ${if (settings.aiModelWifiOnly) "Wi-Fi-only is enabled." else "Your current network may be metered."}"
                            }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingOptionalModelAction = null
                            if (remove) viewModel.removeOptionalModel(modelId)
                            else viewModel.downloadOptionalModel(modelId)
                        }) { Text(if (remove) "Remove model" else "Confirm download") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingOptionalModelAction = null }) { Text("Not now") }
                    }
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
            SettingsTile(
                icon = Icons.Default.Psychology,
                accent = LocalDirectorXColors.current.accentTertiary,
                label = "Built-in AI models",
                description = formatStorageBytes(projectStorage.bundledModelBytes)
            ) {
                SettingsStatusBadge(
                    text = formatStorageBytes(projectStorage.bundledModelBytes),
                    accent = if (projectStorage.bundledModelBytes > 0L) LocalDirectorXColors.current.accentTertiary else LocalDirectorXColors.current.overlay
                )
            }
            SettingsTile(
                icon = Icons.Default.Psychology,
                accent = LocalDirectorXColors.current.accentSecondary,
                label = "Installed optional AI models",
                description = formatStorageBytes(projectStorage.optionalModelBytes)
            ) {
                SettingsStatusBadge(
                    text = formatStorageBytes(projectStorage.optionalModelBytes),
                    accent = if (projectStorage.optionalModelBytes > 0L) LocalDirectorXColors.current.accentSecondary else LocalDirectorXColors.current.overlay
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

        } // End SettingsCategory.APP content

        if (selectedCategory == SettingsCategory.DIAGNOSTICS) {
            Box(modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_DIAGNOSTICS_PAGE)) {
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

            }
        }

        val privacyActionLabels = privacyDashboardActionLabels()
        if (selectedCategory == SettingsCategory.PRIVACY) {
            PrivacyDashboardPanel(
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_PRIVACY_PAGE),
                actionsFor = { entry ->
                    privacyDashboardActions(
                        entry = entry,
                        updateCheckEnabled = settings.updateCheckEnabled,
                        onExportDiagnostics = { viewModel.exportDiagnosticBundle() },
                        onDisableUpdateCheck = { viewModel.setUpdateCheckEnabled(false) },
                        labels = privacyActionLabels,
                    )
                }
            )
            SettingsSection(
                title = stringResource(R.string.settings_mediapipe_consent),
                description = stringResource(R.string.settings_mediapipe_consent_description)
            ) {
                SettingsSwitch(
                    icon = Icons.Default.PrivacyTip,
                    accent = LocalDirectorXColors.current.success,
                    label = stringResource(R.string.settings_mediapipe_consent),
                    description = stringResource(R.string.settings_mediapipe_consent_description),
                    checked = settings.mediaPipeConsentVersion >=
                        com.directorx.editor.engine.MediaPipeUsageGate.CONSENT_VERSION,
                    onChanged = viewModel::setMediaPipeConsent
                )
            }
        }

        if (selectedCategory == SettingsCategory.THIRD_PARTY) {
            Box(modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_LICENSES_PAGE)) {
                OpenSourceLicensesPanel()
            }
        }


        // About is shown only on the main Settings overview, at the very bottom.
        if (selectedCategory == null) {
            // About
            SettingsSection(
                title = stringResource(R.string.settings_about),
                description = stringResource(R.string.settings_about_description)
            ) {
                SettingsInfo(Icons.Default.Info, stringResource(R.string.settings_version), BuildConfig.VERSION_NAME, LocalDirectorXColors.current.accent)
                SettingsInfo(Icons.Default.AutoAwesome, stringResource(R.string.brand_credit), "AssayFlux", LocalDirectorXColors.current.accentTertiary)
                SettingsInfo(Icons.Default.Tune, stringResource(R.string.media_handling_engine_credit), "C++20 · MOLI", LocalDirectorXColors.current.accent)
                SettingsInfo(Icons.Default.AutoAwesome, stringResource(R.string.settings_ai_editing_tool), "SABNAM", LocalDirectorXColors.current.accentTertiary)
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
                            contentDescription = stringResource(R.string.brand_signature_content_description),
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
                    text = appearanceMode.displayLabel(),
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
                            text = appearanceMode.displayLabel(),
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
                        text = stringResource(R.string.settings_appearance_preview_motion, customization.motion.displayLabel()),
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.motion"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.settings_appearance_preview_feedback, customization.pressFeedback.displayLabel()),
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.feedback"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.settings_appearance_preview_shadow, customization.shadow.displayLabel()),
                        modifier = Modifier.weight(1f).testTag("settings.appearance.preview.shadow"),
                        color = colors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_appearance_preview_motion_duration, customization.motionIntensityPercent, customization.transitionDurationScalePercent),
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
            ),
            Triple(SettingsCategory.PRIVACY, stringResource(R.string.settings_privacy_category_title), stringResource(R.string.settings_privacy_category_description)),
            Triple(SettingsCategory.THIRD_PARTY, stringResource(R.string.settings_third_party_category_title), stringResource(R.string.settings_third_party_category_description)),
            Triple(SettingsCategory.DIAGNOSTICS, stringResource(R.string.settings_diagnostics_category_title), stringResource(R.string.settings_diagnostics_category_description))
        ).forEach { (category, title, description) ->
            val (icon, accent) = when (category) {
                SettingsCategory.EXPORT -> Icons.Default.Movie to LocalDirectorXColors.current.accentTertiary
                SettingsCategory.EDITING -> Icons.Default.Timeline to LocalDirectorXColors.current.accent
                SettingsCategory.AI_STORAGE -> Icons.Default.Psychology to LocalDirectorXColors.current.success
                SettingsCategory.APPEARANCE -> Icons.Default.Palette to LocalDirectorXColors.current.accentSecondary
                SettingsCategory.APP -> Icons.Default.Tune to LocalDirectorXColors.current.accentTertiary
                SettingsCategory.MEMBERSHIP -> Icons.Default.WorkspacePremium to LocalDirectorXColors.current.success
                SettingsCategory.PRIVACY -> Icons.Default.Shield to LocalDirectorXColors.current.accentTertiary
                SettingsCategory.THIRD_PARTY -> Icons.Default.Info to LocalDirectorXColors.current.accentSecondary
                SettingsCategory.DIAGNOSTICS -> Icons.Default.BugReport to LocalDirectorXColors.current.accent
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
                            SettingsCategory.PRIVACY -> DirectorXTestTags.SETTINGS_CATEGORY_PRIVACY
                            SettingsCategory.THIRD_PARTY -> DirectorXTestTags.SETTINGS_CATEGORY_THIRD_PARTY
                            SettingsCategory.DIAGNOSTICS -> DirectorXTestTags.SETTINGS_CATEGORY_DIAGNOSTICS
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
internal fun AppearanceMode.displayLabel(): String = stringResource(
    when (this) {
        AppearanceMode.PRIMARY_BRAND -> R.string.appearance_theme_primary_brand
        AppearanceMode.MIDNIGHT_CINEMA -> R.string.appearance_theme_midnight_cinema
        AppearanceMode.FOREST_ATELIER -> R.string.appearance_theme_forest_atelier
        AppearanceMode.BURGUNDY_EDITORIAL -> R.string.appearance_theme_burgundy_editorial
        AppearanceMode.OCEAN_STUDIO -> R.string.appearance_theme_ocean_studio
        AppearanceMode.GRAPHITE_LUXE -> R.string.appearance_theme_graphite_luxe
        AppearanceMode.SANDSTONE -> R.string.appearance_theme_sandstone
        AppearanceMode.LAVENDER_FILM -> R.string.appearance_theme_lavender_film
        AppearanceMode.COPPER_STUDIO -> R.string.appearance_theme_copper_studio
        AppearanceMode.ARCTIC_MINIMAL -> R.string.appearance_theme_arctic_minimal
        AppearanceMode.HIGH_CONTRAST -> R.string.appearance_theme_high_contrast_light
        AppearanceMode.HIGH_CONTRAST_DARK -> R.string.appearance_theme_high_contrast_dark
        AppearanceMode.DARK -> R.string.appearance_theme_primary_brand_legacy
    },
)

@Composable
private fun com.directorx.editor.engine.UiMotion.displayLabel(): String = stringResource(
    when (this) {
        com.directorx.editor.engine.UiMotion.STANDARD -> R.string.appearance_option_standard
        com.directorx.editor.engine.UiMotion.REDUCED -> R.string.appearance_option_reduced
        com.directorx.editor.engine.UiMotion.NONE -> R.string.appearance_option_none
    },
)

@Composable
private fun com.directorx.editor.engine.UiPressFeedback.displayLabel(): String = stringResource(
    when (this) {
        com.directorx.editor.engine.UiPressFeedback.RIPPLE -> R.string.appearance_option_ripple
        com.directorx.editor.engine.UiPressFeedback.HIGHLIGHT -> R.string.appearance_option_highlight
        com.directorx.editor.engine.UiPressFeedback.NONE -> R.string.appearance_option_none
    },
)

@Composable
private fun com.directorx.editor.engine.UiShadow.displayLabel(): String = stringResource(
    when (this) {
        com.directorx.editor.engine.UiShadow.OFF -> R.string.appearance_option_off
        com.directorx.editor.engine.UiShadow.SUBTLE -> R.string.appearance_option_subtle
        com.directorx.editor.engine.UiShadow.STANDARD -> R.string.appearance_option_standard
        com.directorx.editor.engine.UiShadow.STRONG -> R.string.appearance_option_strong
    },
)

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
        turnOff = stringResource(R.string.privacy_dashboard_action_turn_off),
    )

private data class PrivacyDashboardActionLabels(
    val exportDiagnostics: String,
    val turnOff: String,
)

/**
 * The actions the Settings privacy dashboard can genuinely run. A category
 * absent from this mapping renders no button at all — the row states where its
 * control lives instead of offering one that does nothing.
 */
private fun privacyDashboardActions(
    entry: PrivacyDashboard.DashboardEntry,
    updateCheckEnabled: Boolean,
    onExportDiagnostics: () -> Unit,
    onDisableUpdateCheck: () -> Unit,
    labels: PrivacyDashboardActionLabels,
): List<PrivacyDashboardAction> = when (entry.category) {
    PrivacyDashboard.Category.SETTINGS_RESET_REPORTS,
    PrivacyDashboard.Category.DIAGNOSTIC_LOGS,
    PrivacyDashboard.Category.CRASH_RECORDS,
    PrivacyDashboard.Category.PROCESS_EXIT_HISTORY ->
        listOf(PrivacyDashboardAction(labels.exportDiagnostics, onExportDiagnostics))

    PrivacyDashboard.Category.ML_MODELS,
    PrivacyDashboard.Category.MEDIAPIPE_METRICS -> emptyList()

    PrivacyDashboard.Category.UPDATE_CHECK ->
        if (updateCheckEnabled) {
            listOf(PrivacyDashboardAction(labels.turnOff, onDisableUpdateCheck))
        } else {
            emptyList()
        }

    else -> emptyList()
}