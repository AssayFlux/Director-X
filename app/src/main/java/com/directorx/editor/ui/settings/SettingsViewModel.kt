package com.directorx.editor.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.directorx.editor.R
import com.directorx.editor.engine.AppSettings
import com.directorx.editor.engine.AppearanceMode
import com.directorx.editor.engine.CustomizationPreset
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.engine.ProxyEngine
import com.directorx.editor.engine.managedMediaDir
import com.directorx.editor.engine.SettingsRepository
import com.directorx.editor.engine.UpdateChecker
import com.directorx.editor.engine.GraniteTtmForecaster
import com.directorx.editor.engine.InpaintingEngine
import com.directorx.editor.engine.StyleTransferEngine
import com.directorx.editor.engine.FrameInterpolationEngine
import com.directorx.editor.engine.UpscaleEngine
import com.directorx.editor.engine.VideoMattingEngine
import com.directorx.editor.engine.Siglip2RuntimeInstaller
import com.directorx.editor.engine.Siglip2ModelPackageManager
import com.directorx.editor.engine.ModelPackageRegistry
import com.directorx.editor.engine.ModelDownloadManager
import com.directorx.editor.engine.BundledModelAssets
import com.directorx.editor.engine.ModelPackageDownloadWorker
import com.directorx.editor.engine.TapToSegmentEngine
import com.directorx.editor.engine.TtsEngine
import com.directorx.editor.engine.segmentation.SegmentationEngine
import com.directorx.editor.engine.whisper.WhisperEngine
import com.directorx.editor.ai.GraniteEditModel
import android.net.Uri
import com.directorx.editor.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collect
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class OptionalModelPackageUi(
    val id: String,
    val name: String,
    val description: String,
    val licenseSummary: String,
    val expectedBytes: Long,
    val installedBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val etaSeconds: Long = -1L,
    val progress: Float = 0f,
    val ready: Boolean = false,
    val downloading: Boolean = false,
    val error: Boolean = false,
    val workState: String? = null,
    val currentFileName: String? = null,
)

data class DiagnosticExportBundleUi(
    val path: String,
    val fileName: String,
    val sizeBytes: Long
)

data class ProjectStorageUiState(
    val managedMediaBytes: Long = 0L,
    val proxyCacheBytes: Long = 0L,
    val optionalModelBytes: Long = 0L,
    val bundledModelBytes: Long = 0L,
    val isClearingProxies: Boolean = false,
    val feedbackMessage: String? = null
) {
    val totalBytes: Long get() = managedMediaBytes + proxyCacheBytes + optionalModelBytes + bundledModelBytes
}

data class DiagnosticExportUiState(
    val isExporting: Boolean = false,
    val bundle: DiagnosticExportBundleUi? = null,
    val message: String? = null,
    val errorMessage: String? = null
)

data class SettingsResetNoticeUiState(
    val reportId: String,
    val recordedAtEpochMs: Long,
)

data class UpdateCheckUiState(
    val isChecking: Boolean = false,
    val latestVersion: String? = null,
    val releaseUrl: String? = null,
    val message: String? = null,
    val isError: Boolean = false,
) {
    val updateAvailable: Boolean get() = latestVersion != null && releaseUrl != null
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repo: SettingsRepository,
    private val whisperEngine: WhisperEngine,
    private val segmentationEngine: SegmentationEngine,
    private val tapToSegmentEngine: TapToSegmentEngine,
    private val ttsEngine: TtsEngine,
    private val mediaPipeGate: com.directorx.editor.engine.MediaPipeUsageGate,
    private val diagnosticBundleBuilder: DiagnosticBundleBuilder,
    private val updateChecker: UpdateChecker,
    private val proxyEngine: ProxyEngine,
    private val graniteTtmForecaster: GraniteTtmForecaster,
    private val graniteEditModel: GraniteEditModel,
    private val inpaintingEngine: InpaintingEngine,
    private val styleTransferEngine: StyleTransferEngine,
    private val frameInterpolationEngine: FrameInterpolationEngine,
    private val upscaleEngine: UpscaleEngine,
    private val videoMattingEngine: VideoMattingEngine,
    private val siglip2RuntimeInstaller: Siglip2RuntimeInstaller,
    private val siglip2ModelPackageManager: Siglip2ModelPackageManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())
    /** Dedicated typed stream for the future Appearance & Customization screen. */
    val uiCustomization: StateFlow<UiCustomization> = settings
        .map { it.uiCustomization }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiCustomization())


    val whisperModelState = whisperEngine.modelState
    val segmentationModelState = segmentationEngine.modelState
    val tapSegmentModelState = tapToSegmentEngine.modelState

    private val _optionalModelPackages = MutableStateFlow<List<OptionalModelPackageUi>>(emptyList())
    val optionalModelPackages: StateFlow<List<OptionalModelPackageUi>> = _optionalModelPackages.asStateFlow()
    private val workManager = WorkManager.getInstance(appContext)
    private val modelWorkInfos = MutableStateFlow<Map<String, WorkInfo>>(emptyMap())
    private var siglip2ModelJob: Job? = null
    val siglip2RuntimeState = siglip2RuntimeInstaller.state
    val siglip2ModelPackageState = siglip2ModelPackageManager.state
    private val _graniteEditModelInstalled = MutableStateFlow(false)
    val graniteEditModelInstalled: StateFlow<Boolean> = _graniteEditModelInstalled.asStateFlow()
    private val _graniteTtmModelInstalled = MutableStateFlow(false)
    val graniteTtmModelInstalled: StateFlow<Boolean> = _graniteTtmModelInstalled.asStateFlow()

    private val _projectStorage = MutableStateFlow(ProjectStorageUiState())
    val projectStorage: StateFlow<ProjectStorageUiState> = _projectStorage.asStateFlow()

    private val _diagnosticExport = MutableStateFlow(DiagnosticExportUiState())
    val diagnosticExport: StateFlow<DiagnosticExportUiState> = _diagnosticExport.asStateFlow()

    private val _settingsResetNotice = MutableStateFlow<SettingsResetNoticeUiState?>(null)
    val settingsResetNotice: StateFlow<SettingsResetNoticeUiState?> = _settingsResetNotice.asStateFlow()

    private val _updateCheck = MutableStateFlow(UpdateCheckUiState())
    val updateCheck: StateFlow<UpdateCheckUiState> = _updateCheck.asStateFlow()

    init {
        refreshSettingsResetNoticeAfterSettingsLoad()
        refreshSiglip2()
        observeModelPackageWork()
        viewModelScope.launch {
            BundledModelAssets.progress.collect { progress ->
                if (!progress.isRunning && progress.completedFiles > 0) {
                    refreshProjectStorage()
                }
            }
        }
    }

    fun refreshOptionalModelPackages() {
        viewModelScope.launch {
            val previousStates = _optionalModelPackages.value.associateBy { it.id }
            val entries = withContext(Dispatchers.IO) {
                val lamaReady = inpaintingEngine.verifyModel()
                val udnieReady = styleTransferEngine.verifyStyleModel()
                val rifeReady = frameInterpolationEngine.verifyModel()
                val upscaleReady = upscaleEngine.verifyModel()
                val modnetReady = videoMattingEngine.verifyModel()
                listOf(
                    OptionalModelPackageUi("lama", "LaMa-Dilated · Object removal", "Optional inpainting model", "Apache-2.0 · retain Qualcomm and original LaMa notices", 183_000_000L, File(appContext.filesDir, "models/inpainting/lama_dilated.onnx").length(), ready = lamaReady),
                    OptionalModelPackageUi("udnie", "Udnie · Neural style transfer", "Optional artistic style model", "BSD-3-Clause model card / Apache-2.0 repository metadata · preserve both notices", 6_728_029L, File(appContext.filesDir, "models/style-transfer/udnie-9.onnx").length(), ready = udnieReady),
                    OptionalModelPackageUi("rife", "RIFE 4.9 · Frame interpolation", "Optional frame generation model", "MIT model export · retain Practical-RIFE attribution", 21_458_882L, File(appContext.filesDir, "models/rife/rife49.onnx").length(), ready = rifeReady),
                    OptionalModelPackageUi("upscale", "Real-ESRGAN x4plus · Upscaling", "Optional image and video upscaling model", "BSD-3-Clause", 67_160_311L, File(appContext.filesDir, "models/upscale/real-esrgan-x4plus-128.onnx").length(), ready = upscaleReady),
                    OptionalModelPackageUi("modnet", "MODNet · Portrait matting", "Optional portrait matting model", "Apache-2.0 · retain MODNet and Xenova notices", 6_950_000L, File(appContext.filesDir, "models/matting/modnet-portrait-quantized.onnx").length(), ready = modnetReady),
                )
            }
            _optionalModelPackages.value = entries.map { item ->
                val work = modelWorkInfos.value[item.id]
                val active = work?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)
                val fallbackProgress = when (item.id) {
                    "lama" -> inpaintingEngine.downloadProgress.value
                    "udnie" -> styleTransferEngine.downloadProgress.value
                    "rife" -> frameInterpolationEngine.downloadProgress.value
                    "upscale" -> upscaleEngine.downloadProgress.value
                    "modnet" -> videoMattingEngine.downloadProgress.value
                    else -> 0f
                }
                val downloaded = work?.progress?.getLong(ModelPackageRegistry.KEY_BYTES_DOWNLOADED, 0L) ?: 0L
                val total = work?.progress?.getLong(ModelPackageRegistry.KEY_TOTAL_BYTES, item.expectedBytes) ?: item.expectedBytes
                item.copy(
                    downloading = active,
                    progress = work?.let {
                        ModelPackageRegistry.progressValue(it.progress, fallbackProgress, active)
                    } ?: fallbackProgress,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    speedBytesPerSecond = work?.progress?.getLong(ModelPackageRegistry.KEY_SPEED_BPS, 0L) ?: 0L,
                    etaSeconds = work?.progress?.getLong(ModelPackageRegistry.KEY_ETA_SECONDS, -1L) ?: -1L,
                    error = !item.ready && (work?.state == WorkInfo.State.FAILED ||
                        (item.installedBytes > 0L || previousStates[item.id]?.error == true) && !active),
                    workState = work?.state?.name,
                    currentFileName = work?.progress?.getString(ModelPackageRegistry.KEY_CURRENT_FILE),
                )
            }
            siglip2ModelPackageManager.refresh()
            val optionalModelDiskBytes = withContext(Dispatchers.IO) {
                listOf(
                    File(appContext.filesDir, "models/inpainting/lama_dilated.onnx"),
                    File(appContext.filesDir, "models/style-transfer/udnie-9.onnx"),
                    File(appContext.filesDir, "models/rife/rife49.onnx"),
                    File(appContext.filesDir, "models/upscale/real-esrgan-x4plus-128.onnx"),
                    File(appContext.filesDir, "models/matting/modnet-portrait-quantized.onnx"),
                ).sumOf(ModelDownloadManager::diskBytesIncludingStaging) +
                    siglip2ModelPackageManager.storageBytesOnDisk() +
                    graniteEditModel.storageBytesOnDisk() +
                    graniteTtmForecaster.storageBytesOnDisk()
            }
            val bundledModelDiskBytes = withContext(Dispatchers.IO) {
                BundledModelAssets.installedBytes(appContext)
            }
            _projectStorage.update {
                it.copy(optionalModelBytes = optionalModelDiskBytes, bundledModelBytes = bundledModelDiskBytes)
            }
        }
    }

    fun refreshSiglip2() {
        siglip2ModelPackageManager.refresh()
        siglip2RuntimeInstaller.refresh()
        viewModelScope.launch(Dispatchers.IO) {
            siglip2RuntimeInstaller.refreshProviderStatus()
        }
    }

    fun isSiglip2RuntimeLicenseAccepted(): Boolean =
        siglip2RuntimeInstaller.isLicenseAccepted()

    private fun allowSiglip2RuntimeDownload(wifiOnly: Boolean): Boolean {
        val result = runCatching {
            siglip2ModelPackageManager.requireDownloadNetworkPolicy(wifiOnly)
        }
        if (result.isFailure) {
            _projectStorage.update {
                it.copy(
                    feedbackMessage = result.exceptionOrNull()?.message
                        ?: "Connect to an unmetered network before downloading the SigLIP2 runtime."
                )
            }
            return false
        }
        return true
    }

    fun installSiglip2Runtime() {
        viewModelScope.launch {
            val settings = repo.settings.first()
            if (!settings.optionalAiModelDownloadsEnabled) {
                _projectStorage.update {
                    it.copy(feedbackMessage = appContext.getString(R.string.ai_model_download_opt_in_required))
                }
                return@launch
            }
            if (!allowSiglip2RuntimeDownload(settings.aiModelWifiOnly)) return@launch
            siglip2RuntimeInstaller.install()
        }
    }

    fun acceptSiglip2RuntimeLicenseAndInstall() {
        viewModelScope.launch {
            val settings = repo.settings.first()
            if (!settings.optionalAiModelDownloadsEnabled) {
                _projectStorage.update {
                    it.copy(feedbackMessage = appContext.getString(R.string.ai_model_download_opt_in_required))
                }
                return@launch
            }
            if (!allowSiglip2RuntimeDownload(settings.aiModelWifiOnly)) return@launch
            siglip2RuntimeInstaller.acceptLicenseAndInstall()
        }
    }

    fun confirmSiglip2RuntimeInstall(
        activity: android.app.Activity,
        optionalDownloadsEnabled: Boolean,
        wifiOnly: Boolean,
    ): Boolean {
        if (!optionalDownloadsEnabled) {
            _projectStorage.update {
                it.copy(feedbackMessage = appContext.getString(R.string.ai_model_download_opt_in_required))
            }
            return false
        }
        if (!allowSiglip2RuntimeDownload(wifiOnly)) return false
        return siglip2RuntimeInstaller.confirmInstall(activity)
    }

    fun cancelSiglip2RuntimeInstall() {
        siglip2RuntimeInstaller.cancelInstall()
    }

    fun uninstallSiglip2Runtime() {
        if (siglip2ModelJob?.isActive == true || modelWorkInfos.value["siglip2"]?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) return
        viewModelScope.launch(Dispatchers.IO) {
            siglip2RuntimeInstaller.uninstall()
            refreshSiglip2()
        }
    }

    fun downloadSiglip2Model() {
        viewModelScope.launch {
            val settings = repo.settings.first()
            if (!settings.optionalAiModelDownloadsEnabled) {
                _projectStorage.update {
                    it.copy(feedbackMessage = appContext.getString(R.string.ai_model_download_opt_in_required))
                }
                return@launch
            }
            val provider = withContext(Dispatchers.IO) { siglip2RuntimeInstaller.probeProvider() }
            if (provider != "QNN_PROVIDER_READY") {
                _projectStorage.update {
                    it.copy(feedbackMessage = "SigLIP2 model download is blocked: Qualcomm QNN provider is not ready ($provider).")
                }
                refreshSiglip2()
                return@launch
            }
            withContext(Dispatchers.IO) {
                siglip2RuntimeInstaller.withModelAccess { siglip2RuntimeInstaller.clearModelValidation() }
            }
            enqueueModelPackageWork("siglip2", settings.aiModelWifiOnly)
        }
    }

    fun cancelSiglip2ModelDownload() {
        workManager.cancelUniqueWork(ModelPackageRegistry.workName("siglip2"))
        siglip2ModelPackageManager.cancelActiveDownload()
    }

    fun validateSiglip2Model() {
        if (siglip2ModelJob?.isActive == true || modelWorkInfos.value["siglip2"]?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) return
        siglip2ModelJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    siglip2RuntimeInstaller.validateModelInference(
                        siglip2ModelPackageManager.modelRootPath(),
                        siglip2ModelPackageManager.tokenizerPath(),
                    )
                }
                refreshSiglip2()
                _projectStorage.update {
                    it.copy(feedbackMessage = if (result == "MODEL_VALIDATED") {
                        "SigLIP2 image and text inference passed on the installed Qualcomm QNN runtime."
                    } else {
                        "SigLIP2 inference validation failed: $result"
                    })
                }
            } finally {
                siglip2ModelJob = null
            }
        }
    }

    fun removeSiglip2Model() {
        if (siglip2ModelJob?.isActive == true || modelWorkInfos.value["siglip2"]?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) return
        siglip2ModelJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    siglip2RuntimeInstaller.withModelAccess {
                        siglip2RuntimeInstaller.closeProviderSessions()
                        siglip2ModelPackageManager.remove()
                        siglip2RuntimeInstaller.clearModelValidation()
                    }
                }
                refreshSiglip2()
                refreshProjectStorage()
                refreshOptionalModelPackages()
                _projectStorage.update { it.copy(feedbackMessage = "Removed the optional SigLIP2 model and tokenizer; the base app and other models are unchanged.") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _projectStorage.update { it.copy(feedbackMessage = failure.message ?: "Could not remove SigLIP2 model files.") }
            } finally {
                siglip2ModelJob = null
            }
        }
    }

    fun refreshGraniteEditModel() {
        viewModelScope.launch {
            _graniteEditModelInstalled.value = withContext(Dispatchers.IO) {
                graniteEditModel.isInstalled()
            }
        }
    }

    fun importGraniteEditModel(uri: Uri) {
        viewModelScope.launch {
            _projectStorage.update { it.copy(feedbackMessage = "Verifying the selected Granite 3.3 model…") }
            try {
                withContext(Dispatchers.IO) { graniteEditModel.installFromUri(uri) }
                _graniteEditModelInstalled.value = true
                refreshProjectStorage()
                val bytes = graniteEditModel.installedBytes()
                _projectStorage.update { it.copy(feedbackMessage = "Granite 3.3 model imported and checksum verified (" + bytes + " bytes).") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                com.directorx.editor.engine.AppLog.e("SettingsViewModel", "Granite 3.3 model import failed", failure)
                _graniteEditModelInstalled.value = false
                _projectStorage.update { it.copy(feedbackMessage = failure.message ?: "Granite model import failed verification.") }
            }
        }
    }

    fun removeGraniteEditModel() {
        viewModelScope.launch {
            val bytes = graniteEditModel.installedBytes()
            val removed = withContext(Dispatchers.IO) { graniteEditModel.removeModel() }
            _graniteEditModelInstalled.value = graniteEditModel.isInstalled()
            refreshProjectStorage()
            _projectStorage.update { it.copy(feedbackMessage = if (removed) {
                "Removed optional Granite 3.3 model; freed " + bytes + " bytes."
            } else {
                "Granite model could not be completely removed. Check device storage."
            }) }
        }
    }
    fun refreshGraniteTtmModel() {
        viewModelScope.launch {
            _graniteTtmModelInstalled.value = withContext(Dispatchers.IO) { graniteTtmForecaster.isInstalled() }
        }
    }

    fun importGraniteTtmModel(modelUri: Uri, manifestUri: Uri) {
        viewModelScope.launch {
            _projectStorage.update { it.copy(feedbackMessage = "Validating Granite TTM model and manifest…") }
            val installed = withContext(Dispatchers.IO) { graniteTtmForecaster.install(modelUri, manifestUri) }
            _graniteTtmModelInstalled.value = installed
            refreshProjectStorage()
            _projectStorage.update { it.copy(feedbackMessage = if (installed) {
                "Granite TTM-R2 model and manifest verified and imported. Forecasting remains advisory; deterministic resource admission stays authoritative."
            } else {
                "Granite TTM-R2 import rejected. Check the ONNX export, pinned source revision, manifest and SHA-256."
            }) }
        }
    }

    fun removeGraniteTtmModel() {
        viewModelScope.launch {
            val removed = graniteTtmForecaster.removeModel()
            _graniteTtmModelInstalled.value = graniteTtmForecaster.isInstalled()
            refreshProjectStorage()
            _projectStorage.update { it.copy(feedbackMessage = if (removed) "Removed the optional Granite TTM-R2 model and manifest." else "Granite TTM-R2 files could not be completely removed.") }
        }
    }
    private fun observeModelPackageWork() {
        ModelPackageRegistry.PACKAGES.forEach { packageInfo ->
            viewModelScope.launch {
                flow {
                    while (true) {
                        val infos = withContext(Dispatchers.IO) {
                            workManager.getWorkInfosForUniqueWork(ModelPackageRegistry.workName(packageInfo.id)).get()
                        }
                        emit(infos)
                        delay(1_000L)
                    }
                }.collect { infos ->
                    // A unique work name can retain completed history alongside a newer retry.
                    // Prefer the live work item so a previous SUCCEEDED record cannot mask a
                    // newly enqueued download after the user removes and reinstalls a package.
                    val work = infos.firstOrNull { info ->
                        info.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)
                    } ?: infos.lastOrNull()
                    modelWorkInfos.update { current ->
                        if (work == null) current - packageInfo.id else current + (packageInfo.id to work)
                    }
                    if (packageInfo.id == "siglip2") {
                        val active = work?.state == WorkInfo.State.RUNNING
                        val queued = work?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED)
                        val progress = work?.progress?.getFloat(ModelPackageRegistry.KEY_PROGRESS, 0f) ?: 0f
                        val error = if (work?.state == WorkInfo.State.FAILED) {
                            work.outputData.getString(ModelPackageRegistry.KEY_ERROR) ?: "SigLIP2 download failed."
                        } else null
                        siglip2ModelPackageManager.syncWorkState(
                            downloading = active,
                            queued = queued,
                            workState = work?.state?.name,
                            progress = progress,
                            errorMessage = error,
                            downloadedBytes = work?.progress?.getLong(ModelPackageRegistry.KEY_BYTES_DOWNLOADED, 0L) ?: 0L,
                            totalBytes = work?.progress?.getLong(
                                ModelPackageRegistry.KEY_TOTAL_BYTES,
                                Siglip2ModelPackageManager.ARCHIVE_BYTES + Siglip2ModelPackageManager.TOKENIZER_BYTES,
                            ) ?: (Siglip2ModelPackageManager.ARCHIVE_BYTES + Siglip2ModelPackageManager.TOKENIZER_BYTES),
                            speedBytesPerSecond = work?.progress?.getLong(ModelPackageRegistry.KEY_SPEED_BPS, 0L) ?: 0L,
                            etaSeconds = work?.progress?.getLong(ModelPackageRegistry.KEY_ETA_SECONDS, -1L) ?: -1L,
                        )
                        if (work?.state == WorkInfo.State.SUCCEEDED) {
                            siglip2ModelPackageManager.refresh()
                            siglip2RuntimeInstaller.refresh()
                        }
                    } else {
                        val active = work?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)
                        _optionalModelPackages.update { list ->
                            list.map { item ->
                                if (item.id != packageInfo.id) item else item.copy(
                                    downloading = active,
                                    progress = work?.let {
                                        ModelPackageRegistry.progressValue(it.progress, item.progress, active)
                                    } ?: item.progress,
                                    downloadedBytes = work?.let {
                                        ModelPackageRegistry.downloadedBytesValue(it.progress, item.downloadedBytes, active)
                                    } ?: item.downloadedBytes,
                                    totalBytes = work?.progress?.getLong(ModelPackageRegistry.KEY_TOTAL_BYTES, item.expectedBytes) ?: item.expectedBytes,
                                    speedBytesPerSecond = work?.progress?.getLong(ModelPackageRegistry.KEY_SPEED_BPS, 0L) ?: 0L,
                                    etaSeconds = work?.progress?.getLong(ModelPackageRegistry.KEY_ETA_SECONDS, -1L) ?: -1L,
                                    error = work?.state == WorkInfo.State.FAILED,
                                    workState = work?.state?.name,
                                    currentFileName = work?.progress?.getString(ModelPackageRegistry.KEY_CURRENT_FILE),
                                )
                            }
                        }
                        if (work?.state == WorkInfo.State.SUCCEEDED) refreshOptionalModelPackages()
                    }
                }
            }
        }
    }

    private fun enqueueModelPackageWork(id: String, wifiOnly: Boolean) {
        val packageInfo = ModelPackageRegistry.packageFor(id) ?: return
        val current = modelWorkInfos.value[id]
        if (current?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ModelPackageDownloadWorker>()
            .setInputData(
                workDataOf(
                    ModelPackageRegistry.KEY_PACKAGE_ID to packageInfo.id,
                    ModelPackageRegistry.KEY_WIFI_ONLY to wifiOnly,
                )
            )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(ModelPackageRegistry.workName(id))
            .build()
        workManager.enqueueUniqueWork(
            ModelPackageRegistry.workName(id),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun downloadOptionalModel(id: String) {
        if (ModelPackageRegistry.packageFor(id) == null || id == "siglip2") return
        viewModelScope.launch {
            val settings = repo.settings.first()
            if (!settings.optionalAiModelDownloadsEnabled) {
                _projectStorage.update {
                    it.copy(feedbackMessage = appContext.getString(R.string.ai_model_download_opt_in_required))
                }
                return@launch
            }
            enqueueModelPackageWork(id, settings.aiModelWifiOnly)
        }
    }

    fun cancelOptionalModelDownload(id: String) {
        workManager.cancelUniqueWork(ModelPackageRegistry.workName(id))
    }

    fun removeOptionalModel(id: String) {
        if (modelWorkInfos.value[id]?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)) return
        viewModelScope.launch {
            // The cached observer is polled every second; recheck WorkManager
            // immediately before deletion so a just-enqueued download cannot
            // publish a model after the user has requested its removal.
            val workActive = withContext(Dispatchers.IO) {
                workManager.getWorkInfosForUniqueWork(ModelPackageRegistry.workName(id)).get()
                    .any { it.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED) }
            }
            if (workActive) {
                _projectStorage.update {
                    it.copy(feedbackMessage = "Cancel the model download before removing this package.")
                }
                return@launch
            }
            val modelFile = when (id) {
                "lama" -> File(appContext.filesDir, "models/inpainting/lama_dilated.onnx")
                "udnie" -> File(appContext.filesDir, "models/style-transfer/udnie-9.onnx")
                "rife" -> File(appContext.filesDir, "models/rife/rife49.onnx")
                "upscale" -> File(appContext.filesDir, "models/upscale/real-esrgan-x4plus-128.onnx")
                "modnet" -> File(appContext.filesDir, "models/matting/modnet-portrait-quantized.onnx")
                else -> null
            } ?: return@launch
            val removal = withContext(Dispatchers.IO) {
                val bytesBefore = ModelDownloadManager.diskBytesIncludingStaging(modelFile)
                when (id) {
                    "lama" -> inpaintingEngine.deleteModel()
                    "udnie" -> styleTransferEngine.deleteStyleModel()
                    "rife" -> frameInterpolationEngine.deleteModel()
                    "upscale" -> upscaleEngine.deleteModel()
                    "modnet" -> videoMattingEngine.deleteModel()
                }
                val remaining = modelFile.exists()
                Triple(bytesBefore, !remaining, remaining)
            }
            refreshOptionalModelPackages()
            refreshProjectStorage()
            _projectStorage.update { state ->
                state.copy(feedbackMessage = if (removal.second) {
                    "Removed optional model; freed ${removal.first} bytes."
                } else if (removal.third) {
                    "Could not completely remove the optional model. Some model data remains on device."
                } else {
                    "Model file was already absent; storage has been refreshed."
                })
            }
        }
    }

    fun setResolution(v: Resolution) = viewModelScope.launch { repo.updateResolution(v) }
    fun setFrameRate(v: Int) = viewModelScope.launch { repo.updateFrameRate(v) }
    fun setAspectRatio(v: AspectRatio) = viewModelScope.launch { repo.updateAspectRatio(v) }
    fun setAutoSave(v: Boolean) = viewModelScope.launch { repo.updateAutoSave(v) }
    fun setAutoSaveInterval(v: Int) = viewModelScope.launch { repo.updateAutoSaveInterval(v.coerceIn(15, 300)) }
    fun setProxyResolution(v: ProxyResolution) = viewModelScope.launch { repo.updateProxyResolution(v) }
    fun setDefaultCodec(codec: String) = viewModelScope.launch { repo.updateDefaultCodec(codec) }
    fun setProxyEnabled(enabled: Boolean) = viewModelScope.launch { repo.updateProxyEnabled(enabled) }
    fun setEditorMode(mode: String) = viewModelScope.launch { repo.updateEditorMode(mode) }
    fun setHapticEnabled(enabled: Boolean) = viewModelScope.launch { repo.updateHapticEnabled(enabled) }
    fun setShowWaveforms(v: Boolean) = viewModelScope.launch { repo.updateShowWaveforms(v) }
    fun setDefaultTrackHeight(v: Int) = viewModelScope.launch { repo.updateDefaultTrackHeight(v) }
    fun setSnapToBeat(v: Boolean) = viewModelScope.launch { repo.updateSnapToBeat(v) }
    fun setSnapToMarker(v: Boolean) = viewModelScope.launch { repo.updateSnapToMarker(v) }
    fun setThumbnailCacheSize(v: Int) = viewModelScope.launch { repo.updateThumbnailCacheSize(v) }
    fun setThumbnailCacheAutomatic() = viewModelScope.launch { repo.clearThumbnailCacheSize() }
    fun setDefaultExportQuality(v: String) = viewModelScope.launch { repo.updateDefaultExportQuality(v) }
    fun setAiModelWifiOnly(v: Boolean) = viewModelScope.launch { repo.updateAiModelWifiOnly(v) }
    fun setOptionalAiModelDownloadsEnabled(v: Boolean) = viewModelScope.launch {
        repo.updateOptionalAiModelDownloadsEnabled(v)
        if (!v) {
            ModelPackageRegistry.PACKAGES.forEach { packageInfo ->
                workManager.cancelUniqueWork(ModelPackageRegistry.workName(packageInfo.id))
            }
            siglip2ModelPackageManager.cancelActiveDownload()
            siglip2RuntimeInstaller.cancelInstall()
        }
    }
    fun setIncludeDiagnosticTimelineShape(v: Boolean) =
        viewModelScope.launch { repo.updateIncludeDiagnosticTimelineShape(v) }
    fun setAppearanceMode(v: AppearanceMode) = viewModelScope.launch { repo.updateAppearanceMode(v) }
    fun applyAppearanceSettings(mode: AppearanceMode, customization: UiCustomization) = viewModelScope.launch {
        repo.updateAppearanceSettings(mode, customization.normalized())
    }
    fun setUiCustomization(value: UiCustomization) =
        viewModelScope.launch { repo.updateUiCustomization(value) }
    fun setCustomizationPreset(value: CustomizationPreset) =
        viewModelScope.launch { repo.updateCustomizationPreset(value) }
    fun resetUiCustomization() = viewModelScope.launch { repo.resetUiCustomization() }

    /**
     * Grant or revoke consent for Google MediaPipe on-device Tasks (selfie
     * segmentation, smart reframe). Revoking closes any live task and blocks
     * recreation until re-consent. See [MediaPipeUsageGate].
     */
    fun setMediaPipeConsent(granted: Boolean) = viewModelScope.launch {
        if (granted) mediaPipeGate.grantConsent() else mediaPipeGate.revokeConsent()
    }

    /** Disclosure surfaced by the MediaPipe consent row. */
    val mediaPipeDisclosure get() = mediaPipeGate.disclosure

    fun setAllowLandscapeMode(enabled: Boolean) = viewModelScope.launch {
        repo.updateAllowLandscapeMode(enabled)
    }

    fun setUpdateCheckEnabled(v: Boolean) = viewModelScope.launch {
        repo.updateUpdateCheckEnabled(v)
        if (!v) {
            // Clear any stale notice the moment the user opts out.
            _updateCheck.value = UpdateCheckUiState()
        }
    }

    /**
     * Run the opt-in passive update check. No-op (other than a feedback
     * message) when the user has not enabled it — the gate is enforced again
     * inside [UpdateChecker] so the network is never touched.
     */
    fun checkForUpdate() {
        if (_updateCheck.value.isChecking) return
        viewModelScope.launch {
            val enabled = repo.settings.first().updateCheckEnabled
            _updateCheck.update { it.copy(isChecking = true, message = null, isError = false) }
            val result = updateChecker.check(userEnabled = enabled)
            _updateCheck.value = when (result) {
                is UpdateChecker.Result.UpdateAvailable -> UpdateCheckUiState(
                    latestVersion = result.latestVersion,
                    releaseUrl = result.releaseUrl,
                    message = null,
                )
                UpdateChecker.Result.UpToDate -> UpdateCheckUiState(
                    message = appContext.getString(R.string.settings_update_up_to_date)
                )
                UpdateChecker.Result.Unavailable -> UpdateCheckUiState(
                    message = appContext.getString(R.string.settings_update_enable_prompt)
                )
                UpdateChecker.Result.Offline -> UpdateCheckUiState(
                    message = appContext.getString(R.string.settings_update_offline),
                    isError = false,
                )
                is UpdateChecker.Result.Failed -> UpdateCheckUiState(
                    message = appContext.getString(R.string.settings_update_check_failed),
                    isError = true,
                )
            }
        }
    }

    fun dismissUpdateCheckMessage() {
        _updateCheck.update { it.copy(message = null, isError = false) }
    }

    fun refreshProjectStorage() {
        viewModelScope.launch {
            val (mediaBytes, proxyBytes, bundledBytes) = withContext(Dispatchers.IO) {
                val media = managedMediaDir(appContext).let { dir ->
                    if (dir.isDirectory) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
                }
                val proxy = proxyEngine.getCacheSize()
                val bundled = BundledModelAssets.installedBytes(appContext)
                Triple(media, proxy, bundled)
            }
            _projectStorage.update {
                it.copy(
                    managedMediaBytes = mediaBytes,
                    proxyCacheBytes = proxyBytes,
                    bundledModelBytes = bundledBytes,
                )
            }
        }
    }

    fun clearProxyCache() {
        if (_projectStorage.value.isClearingProxies) return
        _projectStorage.update { it.copy(isClearingProxies = true, feedbackMessage = null) }
        viewModelScope.launch {
            // A throw here used to leave isClearingProxies true forever, so the control
            // stayed busy and the screen could never retry. Reset in finally, and report
            // what the clear actually did instead of announcing success unconditionally.
            var message: String? = null
            try {
                val result = withContext(Dispatchers.IO) { proxyEngine.clearProxies() }
                message = when {
                    result.failed > 0 -> appContext.getString(
                        R.string.settings_proxy_clear_partial_toast,
                        result.deleted,
                        result.deleted + result.failed
                    )
                    result.keptInUse > 0 -> appContext.getString(
                        R.string.settings_proxy_cleared_kept_toast,
                        result.keptInUse
                    )
                    else -> appContext.getString(R.string.settings_proxy_cleared_toast)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                com.directorx.editor.engine.AppLog.w("SettingsViewModel", "proxy cache clear failed", t)
                message = appContext.getString(R.string.settings_proxy_clear_failed_toast)
            } finally {
                val proxyBytes = runCatching {
                    withContext(NonCancellable + Dispatchers.IO) { proxyEngine.getCacheSize() }
                }.getOrElse { _projectStorage.value.proxyCacheBytes }
                _projectStorage.update {
                    it.copy(
                        proxyCacheBytes = proxyBytes,
                        isClearingProxies = false,
                        feedbackMessage = message ?: it.feedbackMessage
                    )
                }
            }
        }
    }

    fun dismissProjectStorageFeedback() {
        _projectStorage.update { it.copy(feedbackMessage = null) }
    }

    fun setIncludeDiagnosticRawErrorText(v: Boolean) =
        viewModelScope.launch { repo.updateIncludeDiagnosticRawErrorText(v) }

    fun setIncludeDiagnosticHeapDump(v: Boolean) =
        viewModelScope.launch { repo.updateIncludeDiagnosticHeapDump(v) }

    fun exportDiagnosticBundle() {
        if (_diagnosticExport.value.isExporting) return
        viewModelScope.launch {
            _diagnosticExport.update {
                it.copy(isExporting = true, message = null, errorMessage = null)
            }
            try {
                val bundle = diagnosticBundleBuilder.build()
                _diagnosticExport.update {
                    it.copy(
                        isExporting = false,
                        bundle = DiagnosticExportBundleUi(
                            path = bundle.file.absolutePath,
                            fileName = bundle.file.name,
                            sizeBytes = bundle.file.length()
                        ),
                        message = diagnosticExportMessage(
                            timelineShapeRequested = bundle.timelineShapeRequested,
                            timelineShapeIncluded = bundle.timelineShapeIncluded
                        ),
                        errorMessage = null
                    )
                }
            } catch (error: CancellationException) {
                _diagnosticExport.update { it.copy(isExporting = false) }
                throw error
            } catch (error: Exception) {
                _diagnosticExport.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = appContext.getString(R.string.settings_diagnostic_export_create_failed),
                        message = null
                    )
                }
            }
        }
    }

    fun dismissDiagnosticExportMessage() {
        _diagnosticExport.update { it.copy(message = null, errorMessage = null) }
    }

    fun dismissSettingsResetNotice() {
        _settingsResetNotice.value = null
    }

    fun reportDiagnosticShareFailure() {
        _diagnosticExport.update {
            it.copy(
                message = null,
                errorMessage = appContext.getString(R.string.settings_diagnostic_export_share_failed)
            )
        }
    }

    private fun refreshSettingsResetNoticeAfterSettingsLoad() {
        viewModelScope.launch {
            try {
                repo.settings.first()
            } catch (error: CancellationException) {
                throw error
            } catch (e: Exception) {
                com.directorx.editor.engine.AppLog.e("SettingsViewModel", "DataStore read failed, using defaults", e)
            }
            val latest = withContext(Dispatchers.IO) { repo.latestSettingsResetReport() }
            _settingsResetNotice.value = latest?.let {
                SettingsResetNoticeUiState(
                    reportId = it.id,
                    recordedAtEpochMs = it.recordedAtEpochMs,
                )
            }
        }
    }

    private fun diagnosticExportMessage(
        timelineShapeRequested: Boolean,
        timelineShapeIncluded: Boolean
    ): String {
        return when {
            timelineShapeIncluded ->
                appContext.getString(R.string.settings_diagnostic_saved_with_timeline)
            timelineShapeRequested ->
                appContext.getString(R.string.settings_diagnostic_saved_no_timeline)
            else ->
                appContext.getString(R.string.settings_diagnostic_saved_generic)
        }
    }

    /** Reports true only after the model and manifest pass their pinned SHA-256 checks. */
    fun isGraniteTtmModelInstalled(): Boolean = graniteTtmForecaster.isInstalled()
    fun isOfflineTtsModelInstalled(): Boolean = ttsEngine.isOfflineRuntimeAvailable()

}

fun formatStorageBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    return when {
        safeBytes < 1024L -> "$safeBytes B"
        safeBytes < 1024L * 1024L -> "${safeBytes / 1024L} KB"
        safeBytes < 1024L * 1024L * 1024L -> {
            val mb = safeBytes / (1024.0 * 1024.0)
            String.format(java.util.Locale.getDefault(), "%.1f MB", mb)
        }
        else -> {
            val gb = safeBytes / (1024.0 * 1024.0 * 1024.0)
            String.format(java.util.Locale.getDefault(), "%.2f GB", gb)
        }
    }

}
