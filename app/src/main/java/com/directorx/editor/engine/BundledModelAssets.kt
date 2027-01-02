package com.directorx.editor.engine

import android.content.Context
import android.os.SystemClock
import com.directorx.editor.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.MessageDigest

/**
 * Installs the model payloads shipped inside the APK/AAB into app-private
 * storage. This is an extraction step only: each inference engine remains
 * responsible for validating its own model contract before creating a session.
 *
 * The approved source files are packaged from the repository's Models/
 * directories by app/build.gradle.kts. MADAM Granite TTM is excluded while its
 * model-weight redistribution review remains open. No network access or user
 * file picker is involved.
 */
object BundledModelAssets {
    data class Result(
        val installed: List<String>,
        val alreadyPresent: List<String>,
        val unavailable: List<String>,
    )

    private data class Payload(
        val assetPath: String,
        val targetPath: String,
        val sha256: String? = null,
    )

    private val payloads = listOf(
        Payload(
            "SileroVAD/model.onnx",
            "models/audio/silero-vad/model.onnx",
            "a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808",
        ),
        Payload(
            "YAMNet/lite-model_yamnet_tflite_1.tflite",
            "models/audio/yamnet/model.tflite",
            "141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3",
        ),
        Payload(
            "YAMNet/yamnet_class_map.csv",
            "models/audio/yamnet/yamnet_class_map.csv",
            "cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2",
        ),
        Payload(
            "EfficientDetLite0/efficientdet_lite0_int8.tflite",
            "models/vision/efficientdet-lite0.tflite",
            "0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb",
        ),
        Payload(
            "PoseLandmarkerLite/pose_landmarker_lite.task",
            "models/vision/pose-landmarker-lite.task",
            "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a",
        ),
        Payload(
            "WhisperTinyMultilingual/encoder_model.onnx",
            "whisper-multilingual/encoder_model.onnx",
            "6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd",
        ),
        Payload(
            "WhisperTinyMultilingual/decoder_model.onnx",
            "whisper-multilingual/decoder_model.onnx",
            "ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e",
        ),
        Payload(
            "WhisperTinyMultilingual/tokenizer.json",
            "whisper-multilingual/tokenizer.json",
            "27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566",
        ),
        Payload(
            "SelfieSegmenter/SelfieSegmenter.tflite",
            "mediapipe/selfie_segmenter.tflite",
            "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b",
        ),
        Payload(
            "Sam21HieraTiny/Sam2Encoder.onnx",
            "models/sam2/encoder.onnx",
            "4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5",
        ),
        Payload(
            "Sam21HieraTiny/Sam2Decoder.onnx",
            "models/sam2/decoder.onnx",
            "0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247",
        ),
        Payload(
            "SherpaTts/Kokoro/model.onnx",
            "models/tts/kokoro/model.onnx",
            "e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641",
        ),
        Payload(
            "SherpaTts/Kokoro/voices.bin",
            "models/tts/kokoro/voices.bin",
            "a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad",
        ),
        Payload(
            "SherpaTts/Kokoro/tokens.txt",
            "models/tts/kokoro/tokens.txt",
            "4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b",
        ),
        Payload(
            "SherpaTts/Piper/model.onnx",
            "models/tts/piper/model.onnx",
            "96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca",
        ),
        Payload(
            "SherpaTts/Piper/tokens.txt",
            "models/tts/piper/tokens.txt",
            "87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9",
        ),
        Payload(
            "SherpaTts/lexicon-en-us.txt",
            "models/tts/lexicon-en-us.txt",
            "8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a",
        ),
    )

    data class InstallProgress(
        val isRunning: Boolean = false,
        val completedFiles: Int = 0,
        val totalFiles: Int = 0,
        val completedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val currentAsset: String? = null,
        val unavailable: List<String> = emptyList(),
    ) {
        val fraction: Float
            get() = if (totalBytes > 0L) {
                (completedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            } else 0f
    }

    private val _progress = MutableStateFlow(InstallProgress(totalFiles = payloads.size))
    val progress: StateFlow<InstallProgress> = _progress.asStateFlow()

    fun installedBytes(context: Context): Long =
        payloads.sumOf { payload ->
            File(context.applicationContext.filesDir, payload.targetPath)
                .takeIf { it.isFile }?.length() ?: 0L
        }

    private fun markerFingerprint(root: File): String? {
        val entries = payloads.map { payload ->
            val file = File(root, payload.targetPath)
            if (!file.isFile || file.length() <= 0L) return null
            "${payload.targetPath}|${file.length()}|${file.lastModified()}"
        }
        return (listOf("version=${BuildConfig.VERSION_CODE}") + entries).joinToString("\n")
    }

    suspend fun install(context: Context): Result = withContext(Dispatchers.IO) {
        val installed = mutableListOf<String>()
        val present = mutableListOf<String>()
        val unavailable = mutableListOf<String>()
        val coroutineContext = currentCoroutineContext()
        val root = context.applicationContext.filesDir
        // The marker is published only after every packaged payload passes its pinned
        // SHA-256 check. A versionCode bump invalidates it and triggers full verification
        // during repair; model engines retain their own validation before inference.
        val installMarker = File(root, "bundled-model-assets-v${BuildConfig.VERSION_CODE}")
        // The marker records each immutable payload's size and modification time.
        // App-private files cannot be changed by other apps; inference engines still run
        // their own model/checksum validation before use. This avoids hashing hundreds of
        // megabytes on every cold application start.
        val fingerprint = markerFingerprint(root)
        if (installMarker.isFile && fingerprint != null &&
            runCatching { installMarker.readText(Charsets.UTF_8) == fingerprint }.getOrDefault(false)
        ) {
            val bytes = payloads.sumOf { File(root, it.targetPath).length() }
            _progress.value = InstallProgress(
                completedFiles = payloads.size,
                totalFiles = payloads.size,
                completedBytes = bytes,
                totalBytes = bytes,
            )
            return@withContext Result(
                installed = emptyList(),
                alreadyPresent = payloads.map { it.targetPath },
                unavailable = emptyList(),
            )
        }
        val totalAssetBytes = payloads.sumOf { payload ->
            runCatching { context.assets.open(payload.assetPath).use { it.available().toLong() } }
                .getOrDefault(0L)
        }
        var completedBytes = 0L
        var completedFiles = 0
        var lastProgressPublishedAtMs = 0L
        _progress.value = InstallProgress(isRunning = true, totalFiles = payloads.size, totalBytes = totalAssetBytes)
        fun publishProgress(currentAsset: String? = null, inFlightBytes: Long = 0L, force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastProgressPublishedAtMs < 500L) return
            lastProgressPublishedAtMs = now
            _progress.value = InstallProgress(
                isRunning = true,
                completedFiles = completedFiles,
                totalFiles = payloads.size,
                completedBytes = (completedBytes + inFlightBytes).coerceAtMost(totalAssetBytes),
                totalBytes = totalAssetBytes,
                currentAsset = currentAsset,
                unavailable = unavailable.toList(),
            )
        }
        // A stale marker must not survive a failed repair attempt.
        if (installMarker.exists()) installMarker.delete()

        payloads.forEach { payload ->
            val target = File(root, payload.targetPath)
            try {
                coroutineContext.ensureActive()
                migrateLegacyMadamTarget(root, payload.targetPath)
                // Recover the previous complete model if the process died after
                // moving the old target aside but before publishing the staged file.
                val backup = File(target.parentFile ?: root, "${target.name}.previous")
                if (backup.isFile) {
                    val expected = payload.sha256
                    val backupVerified = backup.length() > 0L &&
                        (expected == null || sha256(backup) == expected)
                    val targetVerified = target.isFile && target.length() > 0L &&
                        (expected == null || sha256(target) == expected)
                    if (!targetVerified && backupVerified) {
                        target.delete()
                        check(backup.renameTo(target)) {
                            "Cannot recover previous model copy: ${target.absolutePath}"
                        }
                    } else if (targetVerified || !backupVerified) {
                        backup.delete()
                    }
                }
                if (target.isFile && target.length() > 0L &&
                    (payload.sha256 == null || sha256(target) == payload.sha256)
                ) {
                    present += payload.targetPath
                    completedBytes += target.length()
                    completedFiles++
                    publishProgress(force = true)
                    return@forEach
                }
                val parent = target.parentFile
                    ?: throw IllegalStateException("Missing parent for ${payload.targetPath}")
                check(parent.exists() || parent.mkdirs()) { "Cannot create ${parent.absolutePath}" }
                val staged = File(parent, "${target.name}.installing")
                staged.delete()
                var copiedBytes = 0L
                publishProgress(payload.assetPath, force = true)
                java.io.FileOutputStream(staged).use { fileOutput ->
                    context.assets.open(payload.assetPath).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            fileOutput.write(buffer, 0, count)
                            copiedBytes += count
                            publishProgress(payload.assetPath, copiedBytes)
                        }
                    }
                    fileOutput.fd.sync()
                }
                check(staged.isFile && staged.length() > 0L) { "Empty bundled asset: ${payload.assetPath}" }
                payload.sha256?.let { expected ->
                    check(sha256(staged) == expected) { "Bundled asset checksum mismatch: ${payload.assetPath}" }
                }
                // Keep the previous verified copy until the staged replacement is
                // ready. If publication fails, restore it instead of leaving the
                // model path missing after an interrupted install.
                coroutineContext.ensureActive()
                val stagedLength = staged.length()
                backup.delete()
                val hadTarget = target.exists()
                if (hadTarget) check(target.renameTo(backup)) {
                    "Cannot stage existing model for replacement: ${target.absolutePath}"
                }
                try {
                    check(staged.renameTo(target)) { "Cannot publish ${target.absolutePath}" }
                    check(target.isFile && target.length() == stagedLength) {
                        "Published model failed its size check: ${target.absolutePath}"
                    }
                    backup.delete()
                } catch (failure: Throwable) {
                    target.delete()
                    if (hadTarget && backup.exists()) backup.renameTo(target)
                    throw failure
                }
                installed += payload.targetPath
                completedBytes += stagedLength
                completedFiles++
                publishProgress(force = true)
            } catch (cancelled: CancellationException) {
                File(target.parentFile, "${target.name}.installing").delete()
                _progress.value = _progress.value.copy(isRunning = false)
                throw cancelled
            } catch (failure: Exception) {
                File(target.parentFile, "${target.name}.installing").delete()
                unavailable += payload.targetPath
                completedFiles++
                publishProgress(force = true)
                AppLog.w("BundledModelAssets", "Bundled model asset unavailable: ${payload.assetPath}", failure)
            }
        }
        coroutineContext.ensureActive()
        if (unavailable.isEmpty()) {
            val stagedMarker = File(root, "bundled-model-assets.installing")
            val completedFingerprint = markerFingerprint(root)
                ?: throw IllegalStateException("Cannot publish bundled model marker while a payload is missing")
            java.io.FileOutputStream(stagedMarker).use { markerOutput ->
                markerOutput.write(completedFingerprint.toByteArray(Charsets.UTF_8))
                markerOutput.fd.sync()
            }
            if (installMarker.exists()) installMarker.delete()
            check(stagedMarker.renameTo(installMarker)) { "Unable to publish bundled model installation marker" }
        }
        _progress.value = InstallProgress(
            isRunning = false,
            completedFiles = completedFiles,
            totalFiles = payloads.size,
            completedBytes = completedBytes.coerceAtMost(totalAssetBytes),
            totalBytes = totalAssetBytes,
            unavailable = unavailable.toList(),
        )
        Result(installed, present, unavailable)
    }


    /**
     * Preserve Granite TTM-R2 files installed by older app versions before
     * MAAM was renamed to MADAM. Move only into an absent destination; never
     * overwrite a newer MADAM installation. Normal checksum/manifest validation
     * still runs after migration.
     */
    private fun migrateLegacyMadamTarget(root: File, targetPath: String) {
        if (!targetPath.startsWith("models/madam/")) return
        val legacyPath = targetPath.replaceFirst("models/madam/", "models/maam/")
        val legacy = File(root, legacyPath)
        val target = File(root, targetPath)
        if (!legacy.isFile || target.exists()) return
        val parent = target.parentFile ?: return
        if (!parent.exists() && !parent.mkdirs()) return
        if (!legacy.renameTo(target)) {
            legacy.inputStream().buffered().use { input ->
                target.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            if (target.isFile && target.length() == legacy.length()) legacy.delete()
            else target.delete()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
