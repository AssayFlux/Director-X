package com.directorx.editor.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import java.io.File
import android.os.Build
import android.system.Os
import com.google.android.play.core.splitinstall.SplitInstallException
import com.google.android.play.core.splitinstall.SplitInstallManager
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallSessionState
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallErrorCode
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import java.util.UUID
import com.directorx.editor.nativeengine.MoliEngineBridge
import javax.inject.Inject
import javax.inject.Singleton

data class Siglip2RuntimeInstallState(
    val deviceSupported: Boolean = false,
    val installed: Boolean = false,
    val installing: Boolean = false,
    val progress: Float = 0f,
    val status: String = "Checking Qualcomm runtime support",
    val errorMessage: String? = null,
    val requiresConfirmation: Boolean = false,
    val deliveryAvailable: Boolean = true,
    val providerReady: Boolean = false,
    val modelValidated: Boolean = false,
)

@Singleton
class Siglip2RuntimeInstaller @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val modelAccessMutex = Mutex()
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val manager: SplitInstallManager? = runCatching {
        SplitInstallManagerFactory.create(appContext)
    }.getOrNull()
    private val _state = MutableStateFlow(initialState())
    val state = _state.asStateFlow()
    private var pendingConfirmationState: SplitInstallSessionState? = null
    @Volatile private var activeSessionId: Int? = null
    // A user can opt out while Play Core is still resolving startInstall().
    // Remember cancellation until the asynchronous session ID becomes available.
    @Volatile private var cancelRequested = false
    @Volatile private var cancellationIssuedForSessionId: Int? = null

    private val stateListener = SplitInstallStateUpdatedListener { session ->
        if (MODULE_NAME !in session.moduleNames()) return@SplitInstallStateUpdatedListener
        when (session.status()) {
            SplitInstallSessionStatus.PENDING -> _state.update {
                it.copy(installing = true, progress = 0f, status = "Waiting for Google Play")
            }
            SplitInstallSessionStatus.DOWNLOADING -> {
                val total = session.totalBytesToDownload()
                val progress = if (total > 0L) session.bytesDownloaded().toFloat() / total.toFloat() else 0f
                _state.update {
                    it.copy(installing = true, progress = progress.coerceIn(0f, 1f), status = "Downloading Qualcomm runtime")
                }
            }
            SplitInstallSessionStatus.INSTALLING -> _state.update {
                it.copy(installing = true, progress = 0.98f, status = "Installing Qualcomm runtime")
            }
            SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION -> {
                pendingConfirmationState = session
                _state.update {
                    it.copy(installing = true, requiresConfirmation = true, status = "Google Play requires download confirmation")
                }
            }
            SplitInstallSessionStatus.INSTALLED -> {
                pendingConfirmationState = null
                activeSessionId = null
                cancelRequested = false
                cancellationIssuedForSessionId = null
                refresh()
            }
            SplitInstallSessionStatus.FAILED -> {
                pendingConfirmationState = null
                activeSessionId = null
                cancelRequested = false
                cancellationIssuedForSessionId = null
                _state.update {
                    it.copy(
                        installing = false,
                        requiresConfirmation = false,
                        errorMessage = "Google Play feature installation failed (code ${session.errorCode()})",
                        status = "Runtime installation failed",
                    )
                }
            }
            SplitInstallSessionStatus.CANCELED -> {
                pendingConfirmationState = null
                activeSessionId = null
                cancelRequested = false
                cancellationIssuedForSessionId = null
                _state.update {
                    it.copy(installing = false, requiresConfirmation = false, progress = 0f, status = "Runtime installation canceled")
                }
            }
            else -> Unit
        }
    }

    init {
        manager?.registerListener(stateListener)
        refresh()
    }

    fun refresh() {
        val supported = isDeviceSupported()
        val installed = isRuntimeInstalled()
        val available = manager != null
        _state.update {
            it.copy(
                deviceSupported = supported,
                installed = installed,
                installing = if (installed) false else it.installing,
                progress = if (installed) 1f else if (it.installing) it.progress else 0f,
                providerReady = if (installed) it.providerReady else false,
                modelValidated = isModelValidated(),
                status = when {
                    !supported -> "This device does not expose a supported Qualcomm ARM64 NPU"
                    !available -> "Google Play on-demand delivery is unavailable"
                    !installed -> "Optional Qualcomm runtime available"
                    it.providerReady -> "Qualcomm QNN provider ready"
                    else -> "Runtime installed; QNN provider check required"
                },
                errorMessage = if (installed && it.providerReady) null else it.errorMessage,
                deliveryAvailable = available,
            )
        }
    }

    fun isDeviceSupported(): Boolean {
        // SOC_MANUFACTURER was added in API 31. Guard before reading it so
        // opening Settings on older supported app versions cannot throw
        // NoSuchFieldError during the initial state calculation.
        if (Build.VERSION.SDK_INT < 31) return false
        val manufacturer = Build.SOC_MANUFACTURER
        val qualcomm = manufacturer.equals("QTI", true) || manufacturer.equals("Qualcomm", true)
        return qualcomm && Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }
    }

    fun isRuntimeInstalled(): Boolean =
        runCatching { manager?.installedModules?.contains(MODULE_NAME) == true }.getOrDefault(false)

    fun isLicenseAccepted(): Boolean =
        preferences.getString(LICENSE_ACCEPTED_KEY, null) == LICENSE_VERSION

    fun acceptLicenseAndInstall() {
        preferences.edit().putString(LICENSE_ACCEPTED_KEY, LICENSE_VERSION).apply()
        install()
    }

    fun install() {
        if (!isLicenseAccepted()) {
            _state.update { it.copy(errorMessage = "Accept the Qualcomm AI Model Hub License before installing this runtime") }
            return
        }
        if (!isDeviceSupported()) {
            refresh()
            return
        }
        val splitManager = manager
        if (splitManager == null) {
            _state.update {
                it.copy(deliveryAvailable = false, errorMessage = "Install this app through Google Play to use on-demand runtime modules")
            }
            return
        }
        if (isRuntimeInstalled()) {
            refresh()
            return
        }
        if (_state.value.installing) return
        cancelRequested = false
        cancellationIssuedForSessionId = null
        _state.update { it.copy(installing = true, progress = 0f, errorMessage = null, status = "Requesting Qualcomm runtime from Google Play") }
        splitManager.startInstall(SplitInstallRequest.newBuilder().addModule(MODULE_NAME).build())
            .addOnSuccessListener { sessionId ->
                activeSessionId = sessionId
                if (cancelRequested && cancellationIssuedForSessionId != sessionId) {
                    cancelInstall()
                }
            }
            .addOnFailureListener { failure ->
                cancelRequested = false
                cancellationIssuedForSessionId = null
                val code = (failure as? SplitInstallException)?.errorCode
                val unavailable = code == SplitInstallErrorCode.MODULE_UNAVAILABLE ||
                    code == SplitInstallErrorCode.API_NOT_AVAILABLE
                _state.update {
                    it.copy(
                        installing = false,
                        deliveryAvailable = !unavailable,
                        errorMessage = failure.message ?: "Google Play could not install the optional runtime",
                        status = if (unavailable) "On-demand delivery unavailable" else "Runtime installation failed",
                    )
                }
            }
    }

    fun cancelInstall() {
        val splitManager = manager ?: return
        cancelRequested = true
        // The confirmation listener may have observed a session before the
        // startInstall Task's success callback stored activeSessionId.
        val sessionId = activeSessionId ?: pendingConfirmationState?.sessionId() ?: return
        if (cancellationIssuedForSessionId == sessionId) return
        cancellationIssuedForSessionId = sessionId
        activeSessionId = sessionId
        splitManager.cancelInstall(sessionId)
            .addOnFailureListener { failure ->
                if (cancellationIssuedForSessionId == sessionId) cancellationIssuedForSessionId = null
                cancelRequested = false
                _state.update { it.copy(errorMessage = failure.message ?: "Google Play could not cancel the runtime download") }
            }
    }

    fun isModelValidated(): Boolean =
        isRuntimeInstalled() && runCatching {
            // Legacy Boolean flags are not proof that this model/runtime passed its self-test.
            preferences.getString(MODEL_VALIDATED_KEY, null) == MODEL_VALIDATION_FINGERPRINT
        }.getOrDefault(false)

    fun clearModelValidation() {
        preferences.edit().remove(MODEL_VALIDATED_KEY).apply()
        _state.update { it.copy(modelValidated = false) }
        closeProviderSessions()
        runCatching {
            Class.forName(RUNTIME_CLASS_NAME).getMethod("invalidateModelVerification").invoke(null)
        }
    }

    /** Runs both real QNN graphs with a local text and synthetic RGB image before enabling the model. */
    suspend fun validateModelInference(modelRoot: String, tokenizerPath: String): String =
        withModelAccess { validateModelInferenceLocked(modelRoot, tokenizerPath) }

    /**
     * Reserve QNN's peak session memory from MADAM while the two model graphs
     * are opened and exercised. Sessions are closed before the reservation is
     * released; the MOLI worker obtains its own reservation for each inference.
     */
    private fun validateModelInferenceLocked(modelRoot: String, tokenizerPath: String): String {
        // Every explicit self-test re-verifies the installed model before accepting
        // its validation fingerprint, including after an in-process runtime update.
        clearModelValidation()
        if (!isRuntimeInstalled()) {
            clearModelValidation()
            return "RUNTIME_NOT_INSTALLED"
        }
        val provider = probeProvider()
        if (provider != "QNN_PROVIDER_READY") {
            clearModelValidation()
            return provider
        }
        if (!MoliEngineBridge.isLoaded()) {
            clearModelValidation()
            return "MADAM_MEMORY_ADMISSION_UNAVAILABLE"
        }

        val reservationId = "siglip2-validation-${UUID.randomUUID()}"
        val admission = runCatching {
            MoliEngineBridge.acquireExternalMemory(reservationId, SIGLIP2_MEMORY_ESTIMATE_BYTES)
        }.getOrElse { failure ->
            clearModelValidation()
            return "MADAM_MEMORY_ADMISSION_ERROR:${failure.message ?: failure.javaClass.simpleName}"
        }
        if (admission.isNotBlank()) {
            clearModelValidation()
            return "MADAM_MEMORY_ADMISSION_DENIED:$admission"
        }

        var reservationReleased = false
        val result = try {
            runCatching {
                val runtime = Class.forName(RUNTIME_CLASS_NAME)
                val preprocessing = runtime.getMethod("validatePreprocessingParity").invoke(null) as? String
                check(preprocessing == "PREPROCESSING_PARITY_OK") {
                    preprocessing ?: "SigLIP2 preprocessing parity check failed"
                }
                val tokenizerParity = runtime.getMethod(
                    "validateTokenizerParity", String::class.java
                ).invoke(null, tokenizerPath) as? String
                check(tokenizerParity == "TOKENIZER_PARITY_OK") {
                    tokenizerParity ?: "SigLIP2 Android tokenizer parity check failed"
                }
                val open = runtime.getMethod("openModel", String::class.java)
                val opened = open.invoke(null, modelRoot) as? String
                check(opened == "MODEL_READY") { opened ?: "QNN model session did not open" }

                val text = runtime.getMethod(
                    "embedText", String::class.java, String::class.java, String::class.java
                ).invoke(null, modelRoot, tokenizerPath, "a colorful test image") as FloatArray
                validateEmbedding(text, "text")

                val bitmap = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888)
                try {
                    val pixels = IntArray(224 * 224) { index ->
                        val x = index % 224
                        val y = index / 224
                        val red = (x * 255 / 223) and 0xff
                        val green = (y * 255 / 223) and 0xff
                        val blue = ((x + y) * 255 / 446) and 0xff
                        (0xff shl 24) or (red shl 16) or (green shl 8) or blue
                    }
                    bitmap.setPixels(pixels, 0, 224, 0, 0, 224, 224)
                    val image = runtime.getMethod(
                        "embedImage", String::class.java, Bitmap::class.java
                    ).invoke(null, modelRoot, bitmap) as FloatArray
                    validateEmbedding(image, "image")
                } finally {
                    bitmap.recycle()
                }
                preferences.edit().putString(MODEL_VALIDATED_KEY, MODEL_VALIDATION_FINGERPRINT).apply()
                _state.update { it.copy(providerReady = true, modelValidated = true, errorMessage = null) }
                "MODEL_VALIDATED"
            }.getOrElse { failure ->
                val root = failure.cause ?: failure
                clearModelValidation()
                _state.update {
                    it.copy(errorMessage = root.message ?: "SigLIP2 QNN inference self-test failed")
                }
                "MODEL_VALIDATION_ERROR:${root.message ?: root.javaClass.simpleName}"
            }
        } finally {
            closeProviderSessions()
            reservationReleased = MoliEngineBridge.releaseExternalMemory(reservationId)
        }

        if (!reservationReleased) {
            clearModelValidation()
            _state.update { it.copy(errorMessage = "MADAM could not release the SigLIP2 validation memory reservation") }
            return "MEMORY_ADMISSION_RELEASE_FAILED"
        }
        return result
    }

    suspend fun <T> withModelAccess(block: suspend () -> T): T {
        modelAccessMutex.lock()
        try {
            return block()
        } finally {
            modelAccessMutex.unlock()
        }
    }

    fun closeProviderSessions() {
        runCatching {
            Class.forName(RUNTIME_CLASS_NAME).getMethod("closeSessions").invoke(null)
        }
    }

    fun rankTextQueries(bitmap: Bitmap, queries: List<String>): FloatArray {
        check(isModelValidated()) { "SigLIP2 has not passed its on-device QNN inference self-test" }
        require(queries.isNotEmpty() && queries.size <= 32 && queries.all { it.isNotBlank() }) {
            "SigLIP2 requires 1..32 non-empty text prompts"
        }
        val runtime = Class.forName(RUNTIME_CLASS_NAME)
        val method = runtime.getMethod(
            "rankTextQueries",
            String::class.java,
            String::class.java,
            Bitmap::class.java,
            Array<String>::class.java,
        )
        return method.invoke(
            null,
            File(appContext.filesDir, "models/siglip2").absolutePath,
            File(appContext.filesDir, "models/siglip2/tokenizer.json").absolutePath,
            bitmap,
            queries.toTypedArray(),
        ) as FloatArray
    }

    private fun validateEmbedding(values: FloatArray, label: String) {
        require(values.size == 768 && values.all { it.isFinite() }) {
            "SigLIP2 $label embedding is invalid"
        }
        val norm = kotlin.math.sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        require(norm in 0.98f..1.02f) { "SigLIP2 $label embedding normalization failed" }
    }

    fun confirmInstall(activity: Activity): Boolean {
        val splitManager = manager ?: return false
        val pending = pendingConfirmationState ?: return false
        return runCatching {
            splitManager.startConfirmationDialogForResult(pending, activity, CONFIRMATION_REQUEST_CODE)
        }.getOrDefault(false)
    }

    suspend fun uninstall() {
        withModelAccess {
            // A reinstalled split must rerun the real device/model self-test before
            // MOLI is allowed to schedule SigLIP2 again.
            clearModelValidation()
            manager?.deferredUninstall(listOf(MODULE_NAME))
                ?.addOnSuccessListener { refresh() }
                ?.addOnFailureListener { failure ->
                    _state.update { it.copy(errorMessage = failure.message ?: "Google Play could not remove the optional runtime") }
                }
        }
    }

    fun refreshProviderStatus() {
        val ready = isRuntimeInstalled() && probeProvider() == "QNN_PROVIDER_READY"
        _state.update {
            it.copy(
                providerReady = ready,
                modelValidated = isModelValidated(),
                status = when {
                    !it.deviceSupported -> "This device does not expose a supported Qualcomm ARM64 NPU"
                    !it.installed -> it.status
                    ready -> "Qualcomm QNN provider ready"
                    else -> "Runtime installed; QNN provider unavailable on this device"
                },
            )
        }
    }

    fun probeProvider(): String {
        if (!isRuntimeInstalled()) return "RUNTIME_NOT_INSTALLED"
        return runCatching {
            configureQnnRuntimeSearchPath()
            Class.forName(RUNTIME_CLASS_NAME).getMethod("probe").invoke(null) as? String ?: "QNN_PROBE_INVALID"
        }.getOrElse { "QNN_PROBE_ERROR:${it.javaClass.simpleName}:${it.message.orEmpty()}" }
    }

    /**
     * QNN's Android HTP backend loads DSP skeletons through ADSP_LIBRARY_PATH.
     * The optional feature's native libraries are installed in nativeLibraryDir;
     * retain device-specific vendor DSP directories as additional search paths.
     * This must run before the QNN provider is registered or a session is created.
     */
    private fun configureQnnRuntimeSearchPath() {
        val applicationInfo = appContext.applicationInfo
        val nativeLibraryDir = File(applicationInfo.nativeLibraryDir).canonicalFile
        require(nativeLibraryDir.isDirectory) {
            "Android native library directory is unavailable for the QNN runtime"
        }
        // The Android linker search path includes native libraries from installed
        // split APKs as well as the base APK. Include those directories so QNN can
        // locate HTP DSP skeletons delivered by the on-demand feature.
        val linkerNativeLibraryDirs = System.getProperty("java.library.path").orEmpty()
            .split(File.pathSeparator)
            .filter { it.isNotBlank() }
            .map { File(it).canonicalFile }
        val packagedNativeLibraryDirs = (listOf(nativeLibraryDir) + linkerNativeLibraryDirs)
            .filter { it.isDirectory }
            .distinctBy { it.path }
        val existing = System.getenv("ADSP_LIBRARY_PATH").orEmpty()
        val devicePaths = listOf(
            "/odm/lib/rfsa/adsp",
            "/vendor/lib64/rfsa/adsp",
            "/vendor/lib/rfsa/adsp",
            "/system/lib64/rfsa/adsp",
            "/system/lib/rfsa/adsp",
            "/system/vendor/lib/rfsa/adsp",
            "/vendor/dsp/cdsp",
            "/dsp",
        )
        val paths = (packagedNativeLibraryDirs.map { it.path } + existing.split(';') + devicePaths)
            .filter { it.isNotBlank() && File(it).isDirectory }
            .map { File(it).canonicalPath }
            .distinct()
        require(paths.firstOrNull() == nativeLibraryDir.path &&
            packagedNativeLibraryDirs.all { it.path in paths }
        ) {
            "QNN DSP search path does not include the installed base and feature libraries"
        }
        Os.setenv("ADSP_LIBRARY_PATH", paths.joinToString(";"), true)
    }

    private fun initialState() = Siglip2RuntimeInstallState(
        deviceSupported = isDeviceSupported(),
        installed = isRuntimeInstalled(),
        providerReady = false,
        modelValidated = isModelValidated(),
        deliveryAvailable = manager != null,
        status = when {
            isRuntimeInstalled() -> "Qualcomm runtime installed"
            !isDeviceSupported() -> "This device does not expose a supported Qualcomm ARM64 NPU"
            manager == null -> "Google Play on-demand delivery is unavailable"
            else -> "Optional Qualcomm runtime available"
        },
    )

    companion object {
        const val MODULE_NAME = "siglip2runtime"
        const val QUALCOMM_LICENSE_URL = "https://softwarecenter.qualcomm.com/api/download/software/licenses/ai_model_hub/v1/LICENSE.pdf"
        private const val SIGLIP2_MEMORY_ESTIMATE_BYTES = 2_300L * 1024L * 1024L
        private const val MODEL_VALIDATED_KEY = "siglip2_model_qnn_validation_passed"
        // Changing model weights, tokenizer, Qualcomm runtime or validation code
        // requires a fresh image + text self-test on the actual supported device.
        private const val MODEL_VALIDATION_FINGERPRINT =
            "siglip2-v0700-bc0706bfc4b4f3f05e3d9d2aa362bf72ef181e5b01979792904423e1503bbe69-tokenizer-cb9140fae3ac5122c972d37adf83e1248471a38147ad76f8215c8872c6fd8322-ort-1.28.0-qnn-ep-2.7.0-qairt-2.51.0-djl-tokenizers-0.40.0-validation-v5"
        private const val PREFERENCES_NAME = "siglip2_runtime"
        private const val LICENSE_ACCEPTED_KEY = "qualcomm_ai_model_hub_license_version"
        private const val LICENSE_VERSION = "1"
        private const val CONFIRMATION_REQUEST_CODE = 7201
        private const val RUNTIME_CLASS_NAME = "com.directorx.editor.siglip2runtime.Siglip2QnnRuntime"
    }
}
