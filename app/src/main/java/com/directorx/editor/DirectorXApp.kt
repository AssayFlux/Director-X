package com.directorx.editor

import android.app.Application
import android.content.Context
import com.google.android.play.core.splitcompat.SplitCompat
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.directorx.editor.BuildConfig
import com.directorx.editor.engine.firebase.FirebaseAppCheckInstaller
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.directorx.editor.engine.AppLog
import com.directorx.editor.engine.CrashRecordStore
import com.directorx.editor.nativeengine.MoliEngineBridge
import com.directorx.editor.engine.DebugRuntimePolicy
import com.directorx.editor.engine.HdrDeviceSupport
import com.directorx.editor.engine.HealthEvent
import com.directorx.editor.engine.MemoryTrimDispatcher
import com.directorx.editor.engine.GraniteTtmForecaster
import com.directorx.editor.engine.BundledModelAssets
import com.directorx.editor.engine.whisper.WhisperEngine
import com.directorx.editor.engine.segmentation.SegmentationEngine
import com.directorx.editor.engine.TapToSegmentEngine
import com.directorx.editor.engine.MediaStorePendingRowSweeper
import com.directorx.editor.engine.ProcessExitRecorder
import com.directorx.editor.engine.ProductHealthLedger
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class DirectorXApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var memoryTrimDispatcher: MemoryTrimDispatcher

    @Inject
    lateinit var graniteTtmForecaster: GraniteTtmForecaster

    @Inject
    lateinit var whisperEngineProvider: Provider<WhisperEngine>

    @Inject
    lateinit var segmentationEngineProvider: Provider<SegmentationEngine>

    @Inject
    lateinit var tapToSegmentEngineProvider: Provider<TapToSegmentEngine>

    @Inject
    lateinit var processExitRecorder: ProcessExitRecorder

    @Inject
    lateinit var productHealthLedger: ProductHealthLedger

    @Inject
    lateinit var mediaStorePendingRowSweeper: MediaStorePendingRowSweeper

    @Inject
    lateinit var playBillingRepositoryProvider: Provider<com.directorx.editor.engine.billing.PlayBillingRepository>

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val activityLifecycleCallbacks = object : ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            applicationScope.launch {
                productHealthLedger.record(HealthEvent.WARM_START)
                // Refresh server entitlements and Play purchases whenever the app
                // returns to foreground; never trust a cached local purchase flag.
                playBillingRepositoryProvider.get().refresh()
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    companion object {
        const val CHANNEL_EXPORT = "directorx_export"
        private const val LEGACY_CHANNEL_EXPORT = "clearcut_export"
        // Source from BuildConfig so the constant can never drift from the gradle versionName.
        // Consumed by model-download User-Agent headers, crash reports, and the about dialog —
        // a stale value here would misreport the user's actual build.
        val VERSION: String = BuildConfig.VERSION_NAME
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        SplitCompat.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Load and identify the MOLI orchestration core without advertising
        // unregistered workers as available application capabilities.
        if (MoliEngineBridge.isLoaded()) {
            AppLog.i("MOLI", MoliEngineBridge.engineInfo() ?: "MOLI native core loaded")
        } else {
            AppLog.w("MOLI", "MOLI native core unavailable; no MOLI workers are enabled")
        }
        initializeFirebaseIfConfigured()
        DebugRuntimePolicy.install()
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
        CrashRecordStore(this).installGlobalHandler(VERSION)
        processExitRecorder.recordStartupExitReasons()
        processExitRecorder.startMemoryCapture()
        // Robolectric maps APK assets into its simulated resource space. Extracting
        // the complete offline model bundle there can exhaust the test JVM heap and
        // is unrelated to the UI contracts under test. Real Android processes do
        // not include Robolectric on the classpath, so production startup is unchanged.
        if (!isRobolectricTestRuntime()) {
            // Extract verified model payloads shipped in the APK/AAB into app-private
            // storage before AI engines initialize. This is offline and requires no
            // model picker, import step, or first-run network transfer.
            applicationScope.launch {
                val result = BundledModelAssets.install(this@DirectorXApp)
                AppLog.i(
                    "BundledModelAssets",
                    "Model assets installed=" + result.installed.size + ", cached=" + result.alreadyPresent.size + ", unavailable=" + result.unavailable,
                )
                runCatching { whisperEngineProvider.get().refreshModelState() }
                    .onFailure { AppLog.w("BundledModelAssets", "Whisper model state refresh failed", it) }
                runCatching { segmentationEngineProvider.get().refreshModelState() }
                    .onFailure { AppLog.w("BundledModelAssets", "Segmentation model state refresh failed", it) }
                runCatching { tapToSegmentEngineProvider.get().verifyModel() }
                    .onFailure { AppLog.w("BundledModelAssets", "SAM 2.1 model verification failed", it) }
                // Granite remains advisory; native deterministic admission is authoritative.
                graniteTtmForecaster.runTelemetrySampler()
            }
        }
        createNotificationChannels()
        applicationScope.launch {
            mediaStorePendingRowSweeper.sweep()
        }
        applicationScope.launch {
            productHealthLedger.record(HealthEvent.COLD_START)
        }
        // The probe builds an EGL context and an HEVC decoder; run it here so the
        // export sheet and preview read a cached answer on the main thread.
        applicationScope.launch { HdrDeviceSupport.current }
    }

    override fun onTerminate() {
        unregisterActivityLifecycleCallbacks(activityLifecycleCallbacks)
        applicationScope.cancel()
        super.onTerminate()
    }

    override fun onTrimMemory(level: Int) {
        memoryTrimDispatcher.onTrimMemory(level)
        super.onTrimMemory(level)
    }

    private fun isRobolectricTestRuntime(): Boolean =
        runCatching { Class.forName("org.robolectric.Robolectric", false, javaClass.classLoader) }.isSuccess

    private fun initializeFirebaseIfConfigured() {
        // Firebase client credentials are present in release/CI builds, but
        // Robolectric shares Firebase's process-global DEFAULT app registry
        // across isolated Application instances. Initializing Firebase there
        // makes unrelated JVM UI/unit tests fail with "DEFAULT already exists".
        // Firebase integration is exercised by the dedicated backend/source
        // checks and on-device QA; do not initialize the Android SDK in JVM tests.
        if (isRobolectricTestRuntime()) return

        // Firebase remains disabled in local builds until owner-supplied public
        // Android app configuration is provided through Gradle properties/env.
        if (BuildConfig.FIREBASE_APP_ID.isBlank() ||
            BuildConfig.FIREBASE_API_KEY.isBlank() ||
            BuildConfig.FIREBASE_PROJECT_ID.isBlank()
        ) return

        val options = FirebaseOptions.Builder()
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .build()
        val app = FirebaseApp.initializeApp(this, options) ?: FirebaseApp.getInstance()
        FirebaseAppCheckInstaller.install(app)
    }

    private fun createNotificationChannels() {
        val exportChannel = NotificationChannel(
            CHANNEL_EXPORT,
            "Export Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows video export progress"
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_EXPORT) == null) {
            val legacy = nm.getNotificationChannel(LEGACY_CHANNEL_EXPORT)
            val migrated = legacy?.let { old ->
                NotificationChannel(CHANNEL_EXPORT, "Director X Export Progress", old.importance).apply {
                    description = "Shows Director X video export progress"
                    setShowBadge(old.canShowBadge())
                    enableVibration(old.shouldVibrate())
                    vibrationPattern = old.vibrationPattern
                    enableLights(old.shouldShowLights())
                    lightColor = old.lightColor
                    lockscreenVisibility = old.lockscreenVisibility
                    setSound(old.sound, old.audioAttributes)
                    old.group?.let(::setGroup)
                    setBypassDnd(old.canBypassDnd())
                }
            } ?: exportChannel
            nm.createNotificationChannel(migrated)
        }
    }
}
