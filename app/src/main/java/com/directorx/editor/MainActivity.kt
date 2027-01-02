package com.directorx.editor

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.widget.Toast
import android.graphics.drawable.ColorDrawable
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.core.view.WindowCompat
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.directorx.editor.engine.AppLog
import com.directorx.editor.engine.BundledModelAssets
import com.directorx.editor.engine.AppSettings
import com.directorx.editor.engine.IncomingDocumentIntentParser
import com.directorx.editor.engine.IncomingDocumentItem
import com.directorx.editor.engine.IncomingDocumentKind
import com.directorx.editor.engine.IncomingDocumentMetadata
import com.directorx.editor.engine.IncomingMediaIntentParser
import com.directorx.editor.engine.IncomingMediaItem
import com.directorx.editor.engine.IncomingMediaKind
import com.directorx.editor.engine.ProjectShortcutPlanner
import com.directorx.editor.engine.SettingsRepository
import com.directorx.editor.engine.db.ProjectDao
import com.directorx.editor.engine.resolveMediaDisplayName
import com.directorx.editor.ui.editor.EditorScreen
import com.directorx.editor.ui.editor.LocalTabletopPosture
import com.directorx.editor.ui.projects.ProjectListScreen
import com.directorx.editor.ui.settings.SettingsScreen
import com.directorx.editor.ui.theme.AssayFluxLogo
import com.directorx.editor.ui.theme.DirectorXTheme
import com.directorx.editor.ui.theme.LocalDirectorXColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import java.util.Locale
import java.util.UUID

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            super.attachBaseContext(newBase)
            return
        }
        val languageTag = newBase.getSharedPreferences(
            AppLanguagePreferences.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        ).getString(AppLanguagePreferences.LANGUAGE_TAG_KEY, "").orEmpty()
        if (languageTag.isBlank()) {
            Locale.setDefault(newBase.resources.configuration.locales[0])
            super.attachBaseContext(newBase)
            return
        }
        val appLocales = LocaleList.forLanguageTags(languageTag)
        val localizedConfiguration = Configuration(newBase.resources.configuration)
        localizedConfiguration.setLocales(appLocales)
        Locale.setDefault(appLocales[0])
        super.attachBaseContext(newBase.createConfigurationContext(localizedConfiguration))
    }

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var projectDao: ProjectDao

    private var pendingIncomingMedia by mutableStateOf<List<IncomingMediaItem>>(emptyList())
    private var pendingIncomingDocuments by mutableStateOf<List<IncomingDocumentItem>>(emptyList())
    private var pendingIncomingShareId by mutableStateOf<String?>(null)
    private var pendingIncomingImportRetryToken by mutableIntStateOf(0)
    private var pendingIncomingImportFailed by mutableStateOf(false)
    private var pendingIncomingIntent: Intent? = null
    private var activeIncomingShareRecordId: String? = null
    private val pendingIncomingShareStore by lazy(LazyThreadSafetyMode.NONE) {
        PendingIncomingShareStore(this)
    }
    private var pendingEditorOpen by mutableStateOf<PendingEditorOpen?>(null)
    private var pendingNewProjectShortcut by mutableStateOf(false)
    private var shortcutValidationJob: Job? = null
    private var incomingIntentJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        restorePendingLaunchState(savedInstanceState)
        // A saved Activity Bundle is transient and may be absent when Android
        // recreates a task after process death. Prefer the atomic on-disk share
        // handoff, which remains until the import transaction commits/dismisses.
        pendingIncomingShareStore.load()?.let { record ->
            pendingIncomingIntent = record.intent
            pendingIncomingShareId = record.shareId
            activeIncomingShareRecordId = record.shareId
        }
        // R8.3 — remove the translucent scrim Android draws under the
        // three-button navigation bar when the app is edge-to-edge. We
        // already render full-bleed under that bar, so the scrim adds
        // visual noise without preventing legibility.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        // Only parse the launch intent on a genuinely fresh start. Without
        // this, sharing media into ClearCut, then returning via Recents after
        // the process was killed, re-delivers the original SEND intent and
        // re-imports it into a DUPLICATE project (and duplicate managed-media
        // copies). onNewIntent still handles live re-delivery.
        val processFreshLaunchIntent = shouldProcessLaunchIntent(savedInstanceState, intent)
        if (pendingIncomingIntent != null) {
            val restoredIntent = pendingIncomingIntent
            handleIncomingIntent(restoredIntent, pendingIncomingShareId)
            if (
                processFreshLaunchIntent &&
                isIncomingShareIntent(intent) &&
                restoredIntent != null &&
                !sameIncomingShare(intent, restoredIntent)
            ) {
                showIncomingShareAlreadyPending()
            }
        } else if (processFreshLaunchIntent) {
            handleIncomingIntent(intent)
        }

        setContent {
            val cachedAppearanceMode = remember { settingsRepository.cachedAppearanceMode() }
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings(appearanceMode = cachedAppearanceMode)
            )
            val bundledModelProgress by BundledModelAssets.progress.collectAsStateWithLifecycle()
            // Seed the synchronous startup cache from DataStore after its first read.
            // Future launches can render the user's saved appearance on the first
            // Compose frame instead of briefly showing the default cream palette.
            var orientationSettingsLoaded by remember { mutableStateOf(false) }
            LaunchedEffect(settings.allowLandscapeMode, orientationSettingsLoaded) {
                if (!orientationSettingsLoaded) return@LaunchedEffect
                requestedOrientation = if (settings.allowLandscapeMode) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
                } else {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
            LaunchedEffect(Unit) {
                val persistedSettings = settingsRepository.settings.first()
                settingsRepository.cacheAppearanceMode(persistedSettings.appearanceMode)
                requestedOrientation = if (persistedSettings.allowLandscapeMode) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
                } else {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                orientationSettingsLoaded = true
            }
            DirectorXTheme(appearanceMode = settings.appearanceMode, uiCustomization = settings.uiCustomization) {
                val appearanceColors = LocalDirectorXColors.current
                SideEffect {
                    // Edge-to-edge system bars must follow the selected appearance,
                    // not the device's unrelated light/dark system setting.
                    val lightSystemBarIcons = appearanceColors.background.luminance() > 0.5f
                    val insetsController = WindowCompat.getInsetsController(
                        this@MainActivity.window,
                        this@MainActivity.window.decorView,
                    )
                    insetsController.isAppearanceLightStatusBars = lightSystemBarIcons
                    insetsController.isAppearanceLightNavigationBars = lightSystemBarIcons
                    val systemBarBackground = appearanceColors.background.toArgb()
                    this@MainActivity.window.statusBarColor = systemBarBackground
                    this@MainActivity.window.navigationBarColor = systemBarBackground
                    // Edge-to-edge bars are transparent on current Android versions;
                    // keep the window behind them in sync with the selected palette too.
                    this@MainActivity.window.setBackgroundDrawable(ColorDrawable(systemBarBackground))
                }
                val navController = rememberNavController()
                val currentBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = currentBackStackEntry?.destination?.route
                val rootModifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .semantics { testTagsAsResourceId = true }
                var isTabletopPosture by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    WindowInfoTracker.getOrCreate(this@MainActivity)
                        .windowLayoutInfo(this@MainActivity)
                        .collect { layoutInfo ->
                            isTabletopPosture = layoutInfo.displayFeatures
                                .filterIsInstance<FoldingFeature>()
                                .any { feature ->
                                    feature.state == FoldingFeature.State.HALF_OPENED &&
                                        feature.orientation == FoldingFeature.Orientation.HORIZONTAL
                                }
                        }
                }

                LaunchedEffect(pendingIncomingMedia, currentRoute) {
                    if (pendingIncomingMedia.isNotEmpty() && currentRoute != null && currentRoute != "projects") {
                        navController.navigate("projects") {
                            launchSingleTop = true
                            popUpTo("projects") { inclusive = false }
                        }
                    }
                }

                LaunchedEffect(pendingIncomingDocuments, currentRoute) {
                    if (pendingIncomingDocuments.isNotEmpty() && currentRoute != null && currentRoute != "projects") {
                        navController.navigate("projects") {
                            launchSingleTop = true
                            popUpTo("projects") { inclusive = false }
                        }
                    }
                }

                LaunchedEffect(pendingNewProjectShortcut, currentRoute) {
                    if (pendingNewProjectShortcut && currentRoute != null && currentRoute != "projects") {
                        navController.navigate("projects") {
                            launchSingleTop = true
                            popUpTo("projects") { inclusive = false }
                        }
                    }
                }

                LaunchedEffect(pendingEditorOpen, currentRoute) {
                    val pending = pendingEditorOpen ?: return@LaunchedEffect
                    if (currentRoute == null) return@LaunchedEffect
                    navController.navigate(
                        "editor/${Uri.encode(pending.projectId)}?expectRecovery=${pending.expectRecovery}"
                    ) {
                        launchSingleTop = true
                    }
                    pendingEditorOpen = null
                }

                // Show only the selected Director X splash artwork during launch and exit.
                var splashStage by remember { mutableIntStateOf(1) } // 1=logo, 2=hidden
                var exitingWithBrandSplash by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(2_300L)
                    if (!exitingWithBrandSplash) splashStage = 2
                }
                BackHandler(enabled = currentRoute == "projects" && !exitingWithBrandSplash) {
                    exitingWithBrandSplash = true
                    splashStage = 1
                    lifecycleScope.launch {
                        delay(700L)
                        finish()
                    }
                }

                // The editor consumes back while an in-editor surface is active
                // (panels, tools, selections, compound nesting). At its root,
                // explicitly pop to the dashboard instead of allowing the Activity
                // to finish when the system back dispatcher reaches this host.
                BackHandler(enabled = currentRoute?.startsWith("editor/") == true) {
                    navController.popBackStack("projects", inclusive = false)
                }

                val splashAlpha by animateFloatAsState(
                    targetValue = if (splashStage == 1) 1f else 0f,
                    animationSpec = tween(durationMillis = 320),
                    label = "brandSplashFade"
                )

                CompositionLocalProvider(LocalTabletopPosture provides isTabletopPosture) {
                    Box(modifier = rootModifier) {
                        NavHost(
                            navController = navController,
                            startDestination = "projects",
                            modifier = Modifier.fillMaxSize()
                        ) {
                        composable("projects") {
                            ProjectListScreen(
                                onProjectSelected = { projectId ->
                                    navController.navigate("editor/${Uri.encode(projectId)}?expectRecovery=false")
                                },
                                onSettings = { navController.navigate("settings") },
                                openNewProject = pendingNewProjectShortcut,
                                onNewProjectOpened = { pendingNewProjectShortcut = false },
                                pendingImportItems = pendingIncomingMedia,
                                pendingImportId = pendingIncomingShareId,
                                pendingImportRetryToken = pendingIncomingImportRetryToken,
                                pendingImportFailed = pendingIncomingImportFailed,
                                onPendingImportHandled = {
                                    pendingIncomingImportFailed = false
                                    val retryPending = pendingIncomingShareStore.load() != null
                                    pendingIncomingMedia = emptyList()
                                    pendingIncomingShareId = null
                                    pendingIncomingIntent = null
                                    if (retryPending) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.incoming_share_retry_hint),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                onPendingImportFailed = {
                                    pendingIncomingImportFailed = true
                                },
                                onRetryPendingImport = {
                                    pendingIncomingImportFailed = false
                                    pendingIncomingImportRetryToken++
                                },
                                onPendingImportCommitted = {
                                    consumeCurrentPendingShare()
                                },
                                pendingDocumentItems = pendingIncomingDocuments,
                                onPendingDocumentImportHandled = { pendingIncomingDocuments = emptyList() },
                                onPendingDocumentCommitted = {
                                    consumeCurrentPendingShare()
                                },
                                onPendingDocumentDismissed = {
                                    pendingIncomingDocuments = emptyList()
                                    consumeCurrentPendingShare()
                                }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                onBack = { navController.popBackStack() },
                                onReplayTutorial = {
                                    lifecycleScope.launch {
                                        val projectId = withContext(Dispatchers.IO) {
                                            projectDao.getAllProjectsSnapshot()
                                                .maxByOrNull { it.updatedAt }
                                                ?.id
                                        }
                                        val route = projectId?.let {
                                            "editor/${Uri.encode(it)}?expectRecovery=false&replayTutorial=true"
                                        } ?: "editor/tutorial?replayTutorial=true"
                                        navController.navigate(route)
                                    }
                                }
                            )
                        }
                        composable(
                            route = "editor/tutorial?replayTutorial={replayTutorial}",
                            arguments = listOf(
                                navArgument("replayTutorial") {
                                    type = NavType.BoolType
                                    defaultValue = true
                                }
                            )
                        ) {
                            EditorScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(
                            route = "editor/{projectId}?expectRecovery={expectRecovery}&replayTutorial={replayTutorial}",
                            arguments = listOf(
                                navArgument("expectRecovery") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                },
                                navArgument("replayTutorial") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                }
                            )
                        ) {
                            EditorScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        }
                        if (bundledModelProgress.isRunning || bundledModelProgress.unavailable.isNotEmpty()) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
                                tonalElevation = 4.dp,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    LinearProgressIndicator(
                                        progress = { bundledModelProgress.fraction },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    val percent = (bundledModelProgress.fraction * 100f).toInt()
                                    val failed = bundledModelProgress.unavailable.size
                                    Text(
                                        if (failed > 0) {
                                            "$percent% · ${bundledModelProgress.completedFiles}/${bundledModelProgress.totalFiles} · $failed!"
                                        } else {
                                            "$percent% · ${bundledModelProgress.completedFiles}/${bundledModelProgress.totalFiles} · " +
                                                "${bundledModelProgress.completedBytes / 1_000_000} / ${bundledModelProgress.totalBytes / 1_000_000} MB"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        if (splashStage == 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = splashAlpha }
                                    .background(MaterialTheme.colorScheme.background)
                                    .clearAndSetSemantics { },
                                contentAlignment = Alignment.Center,
                            ) {
                                AssayFluxLogo(
                                    modifier = Modifier
                                        .fillMaxWidth(0.78f),
                                    contentDescription = "Director X",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_PENDING_MEDIA_URIS, ArrayList(pendingIncomingMedia.map { it.uri.toString() }))
        outState.putStringArrayList(KEY_PENDING_MEDIA_KINDS, ArrayList(pendingIncomingMedia.map { it.kind.name }))
        outState.putString(KEY_PENDING_SHARE_ID, pendingIncomingShareId)
        outState.putBoolean(KEY_PENDING_IMPORT_FAILED, pendingIncomingImportFailed)
        outState.putParcelable(KEY_PENDING_INTENT, pendingIncomingIntent)
        outState.putStringArrayList(KEY_PENDING_DOCUMENT_URIS, ArrayList(pendingIncomingDocuments.map { it.uri.toString() }))
        outState.putStringArrayList(KEY_PENDING_DOCUMENT_KINDS, ArrayList(pendingIncomingDocuments.map { it.kind.name }))
        outState.putStringArrayList(KEY_PENDING_DOCUMENT_NAMES, ArrayList(pendingIncomingDocuments.map { it.displayName }))
        outState.putStringArrayList(KEY_PENDING_DOCUMENT_MIMES, ArrayList(pendingIncomingDocuments.map { it.mimeType.orEmpty() }))
        outState.putStringArrayList(KEY_PENDING_DOCUMENT_SIZES, ArrayList(pendingIncomingDocuments.map { it.sizeBytes?.toString().orEmpty() }))
        outState.putString(KEY_PENDING_EDITOR_ID, pendingEditorOpen?.projectId)
        outState.putBoolean(KEY_PENDING_EDITOR_RECOVERY, pendingEditorOpen?.expectRecovery == true)
        outState.putBoolean(KEY_PENDING_NEW_PROJECT, pendingNewProjectShortcut)
    }

    private fun restorePendingLaunchState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        val mediaUris = savedInstanceState.getStringArrayList(KEY_PENDING_MEDIA_URIS).orEmpty()
        val mediaKinds = savedInstanceState.getStringArrayList(KEY_PENDING_MEDIA_KINDS).orEmpty()
        pendingIncomingMedia = mediaUris.zip(mediaKinds).mapNotNull { (rawUri, rawKind) ->
            runCatching {
                IncomingMediaItem(Uri.parse(rawUri), IncomingMediaKind.valueOf(rawKind))
            }.getOrNull()
        }
        pendingIncomingShareId = savedInstanceState.getString(KEY_PENDING_SHARE_ID)
            ?.takeIf { it.isNotBlank() }
        pendingIncomingImportFailed = savedInstanceState.getBoolean(KEY_PENDING_IMPORT_FAILED)
        pendingIncomingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            savedInstanceState.getParcelable(KEY_PENDING_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            savedInstanceState.getParcelable(KEY_PENDING_INTENT)
        }

        val docUris = savedInstanceState.getStringArrayList(KEY_PENDING_DOCUMENT_URIS).orEmpty()
        val docKinds = savedInstanceState.getStringArrayList(KEY_PENDING_DOCUMENT_KINDS).orEmpty()
        val docNames = savedInstanceState.getStringArrayList(KEY_PENDING_DOCUMENT_NAMES).orEmpty()
        val docMimes = savedInstanceState.getStringArrayList(KEY_PENDING_DOCUMENT_MIMES).orEmpty()
        val docSizes = savedInstanceState.getStringArrayList(KEY_PENDING_DOCUMENT_SIZES).orEmpty()
        pendingIncomingDocuments = docUris.indices.mapNotNull { index ->
            runCatching {
                IncomingDocumentItem(
                    uri = Uri.parse(docUris[index]),
                    kind = IncomingDocumentKind.valueOf(docKinds[index]),
                    displayName = docNames[index],
                    mimeType = docMimes.getOrNull(index)?.takeIf { it.isNotBlank() },
                    sizeBytes = docSizes.getOrNull(index)?.toLongOrNull(),
                )
            }.getOrNull()
        }
        val pendingEditorId = savedInstanceState.getString(KEY_PENDING_EDITOR_ID)
        pendingEditorOpen = pendingEditorId?.takeIf { it.isNotBlank() }?.let {
            PendingEditorOpen(it, savedInstanceState.getBoolean(KEY_PENDING_EDITOR_RECOVERY))
        }
        pendingNewProjectShortcut = savedInstanceState.getBoolean(KEY_PENDING_NEW_PROJECT)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun shouldProcessLaunchIntent(savedInstanceState: Bundle?, intent: Intent?): Boolean =
        shouldProcessLaunchIntent(savedInstanceState != null, intent?.flags ?: 0)

    private fun handleIncomingIntent(intent: Intent?, existingShareId: String? = null) {
        if (intent == null) return
        if (isIncomingShareIntent(intent)) {
            val requestedShareId = existingShareId ?: UUID.randomUUID().toString()
            val activeRecord = pendingIncomingShareStore.load()
            if (
                activeIncomingShareRecordId != null &&
                activeIncomingShareRecordId != requestedShareId
            ) {
                if (activeRecord != null && sameIncomingShare(intent, activeRecord.intent)) {
                    // Re-sharing the same source is an explicit retry of the
                    // pending transaction; reuse its idempotency key.
                    handleIncomingMediaIntent(intent, activeIncomingShareRecordId)
                    return
                }
                showIncomingShareAlreadyPending()
                return
            }
            handleIncomingMediaIntent(intent, requestedShareId)
            return
        }
        when (projectShortcutRoute(intent.action)) {
            ProjectShortcutRoute.NEW_PROJECT -> {
                pendingNewProjectShortcut = true
            }
            ProjectShortcutRoute.OPEN_RECENT -> {
                openMostRecentProject()
            }
            ProjectShortcutRoute.NONE -> when (intent.action) {
                ProjectShortcutPlanner.ACTION_RESUME_RECOVERED -> {
                    validateShortcutProject(intent, expectRecovery = true)
                }
                ProjectShortcutPlanner.ACTION_OPEN_LAST_PROJECT -> {
                    validateShortcutProject(intent, expectRecovery = false)
                }
            }
        }
    }

    private fun openMostRecentProject() {
        shortcutValidationJob?.cancel()
        shortcutValidationJob = lifecycleScope.launch {
            val projectId = withContext(Dispatchers.IO) {
                projectDao.getAllProjectsSnapshot()
                    .maxByOrNull { it.updatedAt }
                    ?.id
            }
            if (projectId != null) {
                pendingEditorOpen = PendingEditorOpen(projectId = projectId, expectRecovery = false)
            }
        }
    }

    private fun validateShortcutProject(intent: Intent, expectRecovery: Boolean) {
        pendingEditorOpen = null
        val projectId = intent.getStringExtra(ProjectShortcutPlanner.EXTRA_PROJECT_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return
        shortcutValidationJob?.cancel()
        shortcutValidationJob = lifecycleScope.launch {
            val projectExists = withContext(Dispatchers.IO) {
                projectDao.getProject(projectId) != null
            }
            if (projectExists) {
                pendingEditorOpen = PendingEditorOpen(projectId = projectId, expectRecovery = expectRecovery)
            }
        }
    }

    private fun handleIncomingMediaIntent(intent: Intent, existingShareId: String? = null) {
        val shareId = existingShareId ?: UUID.randomUUID().toString()
        pendingIncomingShareId = shareId
        pendingIncomingImportFailed = false
        pendingIncomingImportRetryToken = 0
        pendingIncomingIntent = Intent(intent)
        // Persist before any provider metadata/read operation can suspend or the
        // Activity can be killed. A failed durable write rejects this handoff
        // rather than pretending the share is recoverable.
        // Persist the small handoff record before making provider permission
        // calls or starting any asynchronous metadata/read operation.
        try {
            pendingIncomingShareStore.save(intent, shareId)
        } catch (error: Exception) {
            AppLog.w("MainActivity", "Could not persist incoming share; handoff was not accepted", error)
            Toast.makeText(
                this,
                getString(R.string.incoming_share_not_saved),
                Toast.LENGTH_LONG,
            ).show()
            pendingIncomingShareId = null
            pendingIncomingIntent = null
            activeIncomingShareRecordId = null
            return
        }
        activeIncomingShareRecordId = shareId
        // Take persistable grants before provider metadata/read calls can
        // suspend. The durable URI record already exists if this process dies.
        persistIncomingUriGrants(intent, incomingIntentUris(intent))
        launchIncomingIntentWork {
            val readableMediaItems = withContext(Dispatchers.IO) {
                readableIncomingMediaItems(intent).also { items ->
                    if (items.isNotEmpty()) {
                        persistIncomingUriGrants(intent, items.map { it.uri })
                    }
                }
            }
            if (readableMediaItems.isNotEmpty()) {
                pendingIncomingMedia = readableMediaItems
                pendingIncomingIntent = null
            } else {
                val readableDocumentItems = withContext(Dispatchers.IO) {
                    readableIncomingDocumentItems(intent).also { items ->
                        if (items.isNotEmpty()) {
                            persistIncomingUriGrants(intent, items.map { it.uri })
                        }
                    }
                }
                if (readableDocumentItems.isNotEmpty()) {
                    pendingIncomingDocuments = readableDocumentItems
                    pendingIncomingShareId = null
                    pendingIncomingIntent = null
                } else {
                    pendingIncomingShareId = null
                    pendingIncomingIntent = null
                    pendingIncomingShareStore.delete()
                    activeIncomingShareRecordId = null
                    Toast.makeText(
                        this,
                        getString(R.string.incoming_share_not_readable),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun handleIncomingDocumentIntent(intent: Intent) {
        // Keep the legacy document entry point on the same durable, bounded
        // handoff path as ACTION_VIEW/SEND/SEND_MULTIPLE.
        handleIncomingIntent(intent)
    }

    private fun launchIncomingIntentWork(work: suspend () -> Unit) {
        incomingIntentJob?.cancel()
        incomingIntentJob = lifecycleScope.launch {
            work()
        }
    }

    private fun isIncomingShareIntent(intent: Intent?): Boolean =
        intent?.action in setOf(Intent.ACTION_VIEW, Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)

    private fun sameIncomingShare(first: Intent?, second: Intent?): Boolean {
        if (first == null || second == null) return false
        return first.action == second.action &&
            first.type == second.type &&
            incomingIntentUris(first).toSet() == incomingIntentUris(second).toSet()
    }

    private fun showIncomingShareAlreadyPending() {
        Toast.makeText(
            this,
            getString(R.string.incoming_share_already_pending),
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun consumeCurrentPendingShare() {
        pendingIncomingShareStore.delete()
        activeIncomingShareRecordId = null
        pendingIncomingShareId = null
        pendingIncomingIntent = null
    }

    private fun incomingIntentUris(intent: Intent): List<Uri> {
        val uris = linkedSetOf<Uri>()
        intent.data?.let(uris::add)
        when (val stream = intent.extras?.get(Intent.EXTRA_STREAM)) {
            is Uri -> uris += stream
            is ArrayList<*> -> stream.filterIsInstance<Uri>().forEach(uris::add)
        }
        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let(uris::add)
            }
        }
        return uris.toList()
    }

    private fun persistIncomingUriGrants(intent: Intent, uris: List<Uri>) {
        if (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION == 0) return
        val hasReadGrant = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
        val hasWriteGrant = intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0
        val grantFlags = when {
            hasReadGrant && hasWriteGrant ->
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            hasReadGrant -> Intent.FLAG_GRANT_READ_URI_PERMISSION
            hasWriteGrant -> Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            else -> return
        }
        uris.forEach { uri ->
            runCatching { contentResolver.takePersistableUriPermission(uri, grantFlags) }
                .onFailure { AppLog.w("MainActivity", "Incoming URI grant is temporary; retaining Activity handoff", it) }
        }
    }

    /**
     * Content-provider calls stay inside the caller's IO context. A cloud-backed
     * DocumentsProvider can block on network or filesystem work even for a
     * seemingly harmless MIME or descriptor lookup.
     */
    private fun readableIncomingMediaItems(intent: Intent): List<IncomingMediaItem> {
        val parsed = IncomingMediaIntentParser.parse(intent) { uri ->
            runCatching { contentResolver.getType(uri) }.getOrNull()
        }
        return parsed.filter { item ->
            runCatching {
                contentResolver.openAssetFileDescriptor(item.uri, "r")?.use { descriptor ->
                    descriptor.length != 0L
                } ?: false
            }.getOrDefault(false)
        }
    }

    private fun readableIncomingDocumentItems(intent: Intent): List<IncomingDocumentItem> {
        val parsed = IncomingDocumentIntentParser.parse(intent) { uri ->
            incomingDocumentMetadata(uri, intent.type)
        }
        return parsed.filter { item ->
            runCatching {
                contentResolver.openAssetFileDescriptor(item.uri, "r")?.use { descriptor ->
                    descriptor.length != 0L
                } ?: false
            }.getOrDefault(false)
        }
    }

    private fun incomingDocumentMetadata(uri: Uri, intentMimeType: String?): IncomingDocumentMetadata {
        return IncomingDocumentMetadata(
            displayName = resolveMediaDisplayName(this, uri),
            mimeType = runCatching { contentResolver.getType(uri) }.getOrNull() ?: intentMimeType,
            sizeBytes = queryOpenableSize(uri)
        )
    }

    private fun queryOpenableSize(uri: Uri): Long? {
        return runCatching {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    companion object {
        private const val KEY_PENDING_MEDIA_URIS = "directorx.pending.media.uris"
        private const val KEY_PENDING_MEDIA_KINDS = "directorx.pending.media.kinds"
        private const val KEY_PENDING_SHARE_ID = "directorx.pending.share.id"
        private const val KEY_PENDING_IMPORT_FAILED = "directorx.pending.import.failed"
        private const val KEY_PENDING_INTENT = "directorx.pending.intent"
        private const val KEY_PENDING_DOCUMENT_URIS = "directorx.pending.document.uris"
        private const val KEY_PENDING_DOCUMENT_KINDS = "directorx.pending.document.kinds"
        private const val KEY_PENDING_DOCUMENT_NAMES = "directorx.pending.document.names"
        private const val KEY_PENDING_DOCUMENT_MIMES = "directorx.pending.document.mimes"
        private const val KEY_PENDING_DOCUMENT_SIZES = "directorx.pending.document.sizes"
        private const val KEY_PENDING_EDITOR_ID = "directorx.pending.editor.id"
        private const val KEY_PENDING_EDITOR_RECOVERY = "directorx.pending.editor.recovery"
        private const val KEY_PENDING_NEW_PROJECT = "directorx.pending.new.project"
        const val ACTION_NEW_PROJECT = "com.directorx.editor.action.NEW_PROJECT"
        const val ACTION_OPEN_RECENT = "com.directorx.editor.action.OPEN_RECENT"
    }
}

private data class PendingEditorOpen(
    val projectId: String,
    val expectRecovery: Boolean,
)

internal enum class ProjectShortcutRoute {
    NEW_PROJECT,
    OPEN_RECENT,
    NONE,
}

internal fun projectShortcutRoute(action: String?): ProjectShortcutRoute = when (action) {
    MainActivity.ACTION_NEW_PROJECT -> ProjectShortcutRoute.NEW_PROJECT
    MainActivity.ACTION_OPEN_RECENT -> ProjectShortcutRoute.OPEN_RECENT
    else -> ProjectShortcutRoute.NONE
}

/**
 * The launch intent should be parsed only on a genuinely fresh start:
 * not after an Activity recreation (state was already handled) and not when
 * relaunched from Recents (`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`), where the
 * original SEND intent is re-delivered and would re-import a duplicate.
 */
internal fun shouldProcessLaunchIntent(isRecreation: Boolean, intentFlags: Int): Boolean {
    if (isRecreation) return false
    return (intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
}
