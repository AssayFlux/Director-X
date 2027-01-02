package com.directorx.editor.ai

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.annotation.Keep
import com.directorx.editor.engine.AppLog
import com.directorx.editor.engine.MemoryTrimAction
import com.directorx.editor.engine.MemoryTrimRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Verified offline Granite 3.3 2B model lifecycle. Import from a local model pack or file. */
@Singleton
class GraniteEditModel @Inject constructor(
    @ApplicationContext private val context: Context,
    memoryTrimRegistry: MemoryTrimRegistry,
) {
    private val lock = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelFile = File(context.filesDir, "models/language/granite-3.3-2b-instruct-Q4_K_M.gguf")
    @Volatile private var loaded = false
    @Volatile private var verifiedFileStamp: FileStamp? = null

    private data class FileStamp(val length: Long, val lastModified: Long)

    init {
        // Model release is asynchronous: never block Android's trim callback
        // while inference is finishing or the model mutex is held.
        memoryTrimRegistry.register(MemoryTrimAction.UNLOAD_LARGE_MODELS, "Granite 3.3 2B") {
            lifecycleScope.launch {
                runCatching { release() }.onFailure { error ->
                    AppLog.w("GraniteEditModel", "MADAM could not unload Granite after memory pressure", error)
                }
            }
        }
    }

    /** Includes the active model plus interrupted import/rollback files for storage accounting. */
    fun storageBytesOnDisk(): Long =
        listOf(
            modelFile,
            File(modelFile.parentFile, "${modelFile.name}.installing"),
            File(modelFile.parentFile, "${modelFile.name}.previous"),
        ).sumOf { file -> if (file.isFile) file.length() else 0L }

    /** Fast UI readiness check. Full SHA-256 is rechecked before every native load. */
    suspend fun isInstalled(): Boolean = lock.withLock {
        recoverPreviousModelLocked()
        val stamp = modelFile.takeIf { it.isFile && it.length() in 1..MAX_MODEL_BYTES }
            ?.let { FileStamp(it.length(), it.lastModified()) }
            ?: return@withLock false
        if (verifiedFileStamp == stamp) return@withLock true
        val verified = verifyGraniteModelPayload()
        verifiedFileStamp = stamp.takeIf { verified }
        verified
    }

    /**
     * Complete an interrupted replacement before reporting model readiness or
     * beginning another import. A verified previous model always wins over a
     * missing/corrupt target; a valid new target makes the backup disposable.
     */
    private suspend fun recoverPreviousModelLocked() {
        val backup = File(modelFile.parentFile, "${modelFile.name}.previous")
        if (!backup.isFile) return
        val targetValid = verifyGraniteModelPayload(modelFile)
        val backupValid = verifyGraniteModelPayload(backup)
        when {
            !targetValid && backupValid -> {
                modelFile.delete()
                check(backup.renameTo(modelFile)) {
                    "Unable to recover the previous verified Granite model"
                }
                verifiedFileStamp = FileStamp(modelFile.length(), modelFile.lastModified())
            }
            targetValid || !backupValid -> backup.delete()
        }
    }

    suspend fun installFromUri(uri: Uri): File = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file") { "Only local model files are accepted" }
        lock.withLock {
            val parent = modelFile.parentFile ?: error("Granite model directory unavailable")
            check(parent.isDirectory || parent.mkdirs()) { "Unable to create Granite model directory" }
            val freeBytes = StatFs(parent.absolutePath).availableBytes
            check(freeBytes >= EXPECTED_BYTES_ESTIMATE + MINIMUM_IMPORT_RESERVE_BYTES) {
                "Not enough free storage to stage the verified Granite model safely"
            }
            val staged = File(parent, "${modelFile.name}.installing")
            staged.delete()
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalArgumentException("Unable to open selected Granite model")
                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                input.use { source ->
                    java.io.FileOutputStream(staged).use { output ->
                        val buffer = ByteArray(1024 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = source.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            require(copied <= MAX_MODEL_BYTES - count) { "Granite model exceeds the safe import size limit" }
                            copied += count
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                require(hash == EXPECTED_SHA256) {
                    "Granite model size or SHA-256 does not match the pinned repository asset"
                }
                if (loaded) {
                    GraniteNativeBridge.nativeUnload()
                    loaded = false
                }
                recoverPreviousModelLocked()
                val backup = File(parent, "${modelFile.name}.previous")
                if (backup.exists()) check(backup.delete()) { "Unable to clear stale Granite model backup" }
                val hadPrevious = modelFile.isFile && verifyGraniteModelPayload(modelFile)
                if (hadPrevious) check(modelFile.renameTo(backup)) {
                    "Unable to stage the previous verified Granite model for replacement"
                } else if (modelFile.exists()) {
                    check(modelFile.delete()) { "Unable to remove the corrupt previous Granite model" }
                }
                try {
                    check(staged.renameTo(modelFile)) { "Unable to publish verified Granite model" }
                    check(verifyGraniteModelPayload(modelFile)) {
                        "Published Granite model failed its pinned SHA-256 verification"
                    }
                    verifiedFileStamp = FileStamp(modelFile.length(), modelFile.lastModified())
                    if (hadPrevious) check(backup.delete()) {
                        "New Granite model is valid but the previous backup could not be removed"
                    }
                } catch (failure: Throwable) {
                    modelFile.delete()
                    if (hadPrevious && backup.exists()) {
                        check(backup.renameTo(modelFile)) {
                            "Granite replacement failed and the previous model could not be restored"
                        }
                    }
                    verifiedFileStamp = null
                    throw failure
                }
                modelFile
            } catch (failure: Throwable) {
                staged.delete()
                throw failure
            }
        }
    }

    /** Remove only the imported optional GGUF; bundled assets and project media are untouched. */
    suspend fun removeModel(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (loaded) {
                GraniteNativeBridge.nativeUnload()
                loaded = false
            }
            val existed = modelFile.exists()
            val backup = File(modelFile.parentFile, "${modelFile.name}.previous")
            val staged = File(modelFile.parentFile, "${modelFile.name}.installing")
            val removed = (!modelFile.exists() || modelFile.delete()) &&
                (!backup.exists() || backup.delete()) &&
                (!staged.exists() || staged.delete())
            verifiedFileStamp = null
            removed && (!existed || !modelFile.exists())
        }
    }

    suspend fun installedBytes(): Long =
        if (isInstalled()) withContext(Dispatchers.IO) { modelFile.length() } else 0L

    suspend fun generateJson(
        prompt: String,
        maxTokens: Int = 1_536,
        onProgress: (Float) -> Unit = {},
    ): String =
        withContext(Dispatchers.Default) {
            require(prompt.isNotBlank() && prompt.length <= 80_000)
            require(maxTokens in 64..2_048)
            lock.withLock {
                recoverPreviousModelLocked()
                if (!loaded) {
                    check(verifyGraniteModelPayload()) {
                        "Granite 3.3 2B is missing or failed pinned size/SHA-256 verification"
                    }
                    verifiedFileStamp = FileStamp(modelFile.length(), modelFile.lastModified())
                    check(GraniteNativeBridge.nativeLoad(modelFile.absolutePath, 4, 4_096)) {
                        "llama.cpp could not load Granite on this device"
                    }
                    loaded = true
                }
                // Reset while this inference exclusively owns the model mutex,
                // before scheduling JNI. A cancellation arriving after this point
                // must never be cleared by nativeGenerate itself.
                GraniteNativeBridge.nativeResetCancel()
                val progressLock = Any()
                var lastReportedProgress = -1f
                val reportProgress: (Float) -> Unit = { value ->
                    val bounded = value.coerceIn(0f, 1f)
                    synchronized(progressLock) {
                        if (bounded > lastReportedProgress) {
                            lastReportedProgress = bounded
                            onProgress(bounded)
                        }
                    }
                }
                val generation = async(Dispatchers.IO) {
                    GraniteNativeBridge.nativeGenerate(prompt, maxTokens)
                }
                val progressPoller = launch(Dispatchers.IO) {
                    var sawGenerationStart = false
                    while (isActive) {
                        val progress = runCatching {
                            GraniteNativeBridge.nativeGetProgress()
                        }.getOrDefault(-1f)
                        if (progress < 0f) {
                            if (sawGenerationStart) break
                            // The native worker may not have entered JNI yet.
                            delay(50L)
                            continue
                        }
                        sawGenerationStart = true
                        runCatching { reportProgress(progress) }
                        delay(100L)
                    }
                }
                try {
                    val output = generation.await()
                        ?: throw IllegalStateException("Granite generation failed or returned no output")
                    runCatching { reportProgress(1f) }
                    output
                } catch (cancelled: CancellationException) {
                    // llama.cpp runs inside a blocking JNI call. Coroutine cancellation
                    // alone cannot stop it; signal the native token loop and join before
                    // releasing the model mutex or allowing a subsequent inference.
                    GraniteNativeBridge.nativeCancel()
                    withContext(NonCancellable) {
                        generation.cancelAndJoin()
                    }
                    throw cancelled
                } finally {
                    progressPoller.cancel()
                }
            }
        }

    private suspend fun verifyGraniteModelPayload(file: File = modelFile): Boolean =
        withContext(Dispatchers.IO) {
            if (!file.isFile || file.length() !in 1..MAX_MODEL_BYTES) return@withContext false
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) } == EXPECTED_SHA256
        }

    suspend fun release() = withContext(Dispatchers.IO) {
        lock.withLock { if (loaded) { GraniteNativeBridge.nativeUnload(); loaded = false } }
    }

    companion object {
        const val EXPECTED_BYTES_ESTIMATE = 1_545_303_328L
        const val MAX_MODEL_BYTES = 2_000_000_000L
        const val EXPECTED_SHA256 = "ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852"
        const val MODEL_ID = "granite-3.3-2b-instruct-q4_k_m"
        private const val MINIMUM_IMPORT_RESERVE_BYTES = 64L * 1024L * 1024L
        const val ESTIMATED_PEAK_MEMORY_BYTES = 2_200L * 1024L * 1024L
    }
}

@Keep
internal object GraniteNativeBridge {
    init { System.loadLibrary("directorx_moli") }
    external fun nativeLoad(modelPath: String, threads: Int, contextTokens: Int): Boolean
    external fun nativeGenerate(prompt: String, maxTokens: Int): String?
    external fun nativeGetProgress(): Float
    external fun nativeResetCancel()
    external fun nativeCancel()
    external fun nativeUnload()
}
