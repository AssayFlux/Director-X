package com.directorx.editor.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update


internal fun recoverInterruptedSiglip2Install(target: File, backup: File, targetIsValid: Boolean): Boolean {
    if (!backup.exists()) return false
    if (targetIsValid) {
        backup.deleteRecursively()
        return true
    }
    if (target.exists()) target.deleteRecursively()
    return backup.renameTo(target)
}

internal fun deleteSiglip2PackageArtifacts(paths: List<File>): Long {
    val bytesBefore = paths.sumOf { path ->
        if (path.isFile) path.length()
        else if (path.isDirectory) path.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        else 0L
    }
    paths.forEach { path ->
        require(path.deleteRecursively() || !path.exists()) {
            "Could not completely remove SigLIP2 package artifact: ${path.name}"
        }
    }
    return bytesBefore
}

data class Siglip2ModelPackageState(
    val installed: Boolean = false,
    val downloading: Boolean = false,
    val queued: Boolean = false,
    val workState: String? = null,
    val progress: Float = 0f,
    val status: String = "Model package not installed",
    val errorMessage: String? = null,
    val installedBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val etaSeconds: Long = -1L,
)

@Singleton
class Siglip2ModelPackageManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val operationMutex = Mutex()
    private val _state = MutableStateFlow(Siglip2ModelPackageState())
    val state = _state.asStateFlow()

    private val modelsRoot = File(context.filesDir, "models")
    private val installDir = File(modelsRoot, "siglip2")
    private val archiveFile = File(context.cacheDir, "siglip2-qualcomm-v070.zip.part")
    private val tokenizerFile = File(context.cacheDir, "siglip2-tokenizer.json.part")
    private val stagingDir = File(modelsRoot, ".siglip2-staging")
    private val previousInstallDir = File(modelsRoot, ".siglip2-previous")
    private val markerFile = File(installDir, ".verified-package")

    @Volatile private var activeConnection: HttpURLConnection? = null

    fun isInstalled(): Boolean = verifyInstalledStructure()

    /** Interrupts a blocking HTTP read immediately when the user cancels a download. */
    fun cancelActiveDownload() {
        activeConnection?.disconnect()
    }

    /** Applies the same unmetered-network policy to Play-delivered runtime splits. */
    fun requireDownloadNetworkPolicy(wifiOnly: Boolean) = checkNetworkPolicy(wifiOnly)

    fun modelRootPath(): String = installDir.absolutePath
    fun tokenizerPath(): String = File(installDir, "tokenizer.json").absolutePath

    /** Restores WorkManager-owned progress after the app process is recreated. */
    fun syncWorkState(
        downloading: Boolean,
        queued: Boolean = false,
        workState: String? = null,
        progress: Float,
        errorMessage: String? = null,
        downloadedBytes: Long = 0L,
        totalBytes: Long = 0L,
        speedBytesPerSecond: Long = 0L,
        etaSeconds: Long = -1L,
    ) {
        _state.update { current ->
            current.copy(
                downloading = downloading,
                queued = queued,
                workState = workState,
                progress = progress.coerceIn(0f, 1f),
                downloadedBytes = downloadedBytes.coerceAtLeast(0L),
                totalBytes = totalBytes.coerceAtLeast(0L),
                speedBytesPerSecond = speedBytesPerSecond.coerceAtLeast(0L),
                etaSeconds = etaSeconds,
                status = when {
                    downloading -> "Downloading SigLIP2 model package"
                    queued -> "SigLIP2 model package queued"
                    errorMessage != null -> "SigLIP2 package download failed"
                    current.installed -> "SigLIP2 model and tokenizer verified"
                    else -> "SigLIP2 model package not installed"
                },
                errorMessage = errorMessage,
            )
        }
    }

    fun refresh() {
        if (!_state.value.downloading) {
            recoverInterruptedSiglip2Install(installDir, previousInstallDir, verifyInstalledStructure())
        }
        val installed = verifyInstalledStructure()
        _state.update {
            it.copy(
                installed = installed,
                installedBytes = if (installed) INSTALLED_BYTES else 0L,
                downloading = it.downloading,
                status = when {
                    installed -> "SigLIP2 model and tokenizer verified"
                    it.downloading -> it.status
                    else -> "SigLIP2 model package not installed"
                },
                errorMessage = if (installed) null else it.errorMessage,
            )
        }
    }

    suspend fun install(
        wifiOnly: Boolean,
        onTransferProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ) = operationMutex.withLock {
        withContext(Dispatchers.IO) {
            require(!verifyInstalledStructure()) { "SigLIP2 model package is already installed" }
            checkNetworkPolicy(wifiOnly)
            modelsRoot.mkdirs()
            val freeBytes = StatFs(context.filesDir.absolutePath).availableBytes
            require(freeBytes >= REQUIRED_FREE_BYTES) {
                "SigLIP2 needs at least ${formatBytes(REQUIRED_FREE_BYTES)} free for download and safe extraction; available ${formatBytes(freeBytes)}"
            }
            // Keep verified-length partial component files across WorkManager retries.
            // downloadVerified resumes them with HTTP Range and revalidates the complete
            // component SHA-256 before extraction/activation.
            stagingDir.deleteRecursively()
            _state.value = Siglip2ModelPackageState(
                downloading = true,
                status = "Downloading Qualcomm SigLIP2 model archive",
            )
            try {
                downloadVerified(
                    ARCHIVE_URL,
                    archiveFile,
                    ARCHIVE_BYTES,
                    ARCHIVE_SHA256,
                    0f,
                    0.88f,
                    "Downloading SigLIP2 model archive",
                    onProgress,
                    completedBytesBefore = 0L,
                    totalPackageBytes = ARCHIVE_BYTES + TOKENIZER_BYTES,
                    onTransferProgress = onTransferProgress,
                )
                downloadVerified(
                    TOKENIZER_URL,
                    tokenizerFile,
                    TOKENIZER_BYTES,
                    TOKENIZER_SHA256,
                    0.88f,
                    0.04f,
                    "Downloading pinned SigLIP2 tokenizer",
                    onProgress,
                    completedBytesBefore = ARCHIVE_BYTES,
                    totalPackageBytes = ARCHIVE_BYTES + TOKENIZER_BYTES,
                    onTransferProgress = onTransferProgress,
                )
                currentCoroutineContext().ensureActive()
                extractAndVerify(archiveFile, stagingDir, onProgress)
                val tokenizerTarget = File(stagingDir, "tokenizer.json")
                tokenizerFile.copyTo(tokenizerTarget, overwrite = true)
                verifyFile(tokenizerTarget, TOKENIZER_BYTES, TOKENIZER_SHA256)
                File(stagingDir, ".verified-package").writeText(
                    "schema=1\narchive_sha256=$ARCHIVE_SHA256\ntokenizer_sha256=$TOKENIZER_SHA256\n"
                )
                currentCoroutineContext().ensureActive()
                installAtomically(stagingDir, installDir)
                archiveFile.delete()
                tokenizerFile.delete()
                refresh()
                _state.update { it.copy(downloading = false, progress = 1f, status = "SigLIP2 model and tokenizer installed and verified", errorMessage = null) }
                onProgress(1f, "SigLIP2 model package installed and verified")
            } catch (failure: Throwable) {
                val cancellation = if (failure is kotlinx.coroutines.CancellationException) {
                    failure
                } else {
                    runCatching { currentCoroutineContext().ensureActive() }
                        .exceptionOrNull() as? kotlinx.coroutines.CancellationException
                }
                val wasCancelled = cancellation != null
                // Retain partial downloads for a retry. A component is discarded
                // only when its server response or final pinned checksum is invalid.
                stagingDir.deleteRecursively()
                _state.update {
                    it.copy(
                        installed = false,
                        downloading = false,
                        progress = 0f,
                        status = if (wasCancelled) "SigLIP2 download canceled" else "SigLIP2 package verification failed",
                        errorMessage = if (wasCancelled) null else failure.message ?: "SigLIP2 download failed",
                    )
                }
                if (wasCancelled && failure !is kotlinx.coroutines.CancellationException) {
                    cancellation!!.addSuppressed(failure)
                    throw cancellation
                }
                throw failure
            } finally {
                // Partial component files intentionally survive transient failures and
                // cancellation; successful installation removes them above.
            }
        }
    }

    /** Includes verified install files and interrupted staging/archive files for storage disclosure. */
    fun storageBytesOnDisk(): Long =
        directoryBytes(installDir) + directoryBytes(stagingDir) + directoryBytes(previousInstallDir) +
            (if (archiveFile.isFile) archiveFile.length() else 0L) +
            (if (tokenizerFile.isFile) tokenizerFile.length() else 0L)

    suspend fun remove(): Long = operationMutex.withLock {
        withContext(Dispatchers.IO) {
            val bytes = deleteSiglip2PackageArtifacts(
                listOf(installDir, stagingDir, previousInstallDir, archiveFile, tokenizerFile)
            )
            refresh()
            bytes
        }
    }

    private suspend fun downloadVerified(
        sourceUrl: String,
        destination: File,
        expectedBytes: Long,
        expectedSha256: String,
        progressStart: Float,
        progressSpan: Float,
        label: String,
        onProgress: (Float, String) -> Unit,
        completedBytesBefore: Long,
        totalPackageBytes: Long,
        onTransferProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        destination.parentFile?.mkdirs()
        var offset = destination.takeIf { it.isFile }?.length() ?: 0L
        if (offset > expectedBytes) {
            destination.delete()
            offset = 0L
        }
        if (offset == expectedBytes) {
            try {
                verifyFile(destination, expectedBytes, expectedSha256)
                onTransferProgress(completedBytesBefore + expectedBytes, totalPackageBytes)
                return
            } catch (_: Exception) {
                destination.delete()
                offset = 0L
            }
        }

        // Restore persisted component bytes to WorkManager/Settings before the
        // resumed request begins; these bytes were downloaded by an earlier attempt.
        if (offset > 0L) {
            onTransferProgress(completedBytesBefore + offset, totalPackageBytes)
            val fraction = (offset.toDouble() / expectedBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            val resumedProgress = progressStart + progressSpan * fraction
            _state.update { it.copy(downloading = true, progress = resumedProgress, status = label) }
            onProgress(resumedProgress, label)
        }

        val connection = openHttpsFollowingRedirects(sourceUrl, offset)
        activeConnection = connection
        try {
            currentCoroutineContext().ensureActive()
            val statusCode = connection.responseCode
            val append: Boolean
            when {
                offset > 0L && statusCode == HttpURLConnection.HTTP_PARTIAL -> {
                    val contentRange = connection.getHeaderField("Content-Range")
                    val match = contentRange?.let {
                        Regex("^bytes (\\d+)-(\\d+)/(\\d+)$").matchEntire(it.trim())
                    }
                    val rangeStart = match?.groupValues?.get(1)?.toLongOrNull()
                    val rangeEnd = match?.groupValues?.get(2)?.toLongOrNull()
                    val rangeTotal = match?.groupValues?.get(3)?.toLongOrNull()
                    if (rangeStart != offset || rangeEnd != expectedBytes - 1L || rangeTotal != expectedBytes) {
                        destination.delete()
                        throw IOException("Server returned an invalid byte range for the pinned model component")
                    }
                    append = true
                }
                statusCode == HttpURLConnection.HTTP_OK -> {
                    // The origin ignored Range (or no partial existed): restart safely.
                    offset = 0L
                    append = false
                }
                statusCode == 416 && offset > 0L -> {
                    val completeLength = connection.getHeaderField("Content-Range")
                        ?.let { Regex("^bytes \\*/(\\d+)$").matchEntire(it.trim()) }
                        ?.groupValues?.get(1)?.toLongOrNull()
                    if (completeLength == expectedBytes && destination.length() == expectedBytes) {
                        try {
                            verifyFile(destination, expectedBytes, expectedSha256)
                            onTransferProgress(completedBytesBefore + expectedBytes, totalPackageBytes)
                            return
                        } catch (verificationFailure: Exception) {
                            // A full-length 416 response is only reusable when its
                            // pinned digest passes. Delete corrupt bytes so the next
                            // retry performs a clean GET instead of looping on 416.
                            destination.delete()
                            throw verificationFailure
                        }
                    }
                    // The origin's current object is shorter than this partial (or
                    // its range metadata is invalid). Drop the stale prefix so the
                    // next WorkManager attempt performs a clean, checksum-pinned GET.
                    destination.delete()
                    throw IOException("SigLIP2 host rejected the saved byte range; partial data was discarded")
                }
                else -> throw IOException("Model host returned HTTP $statusCode")
            }
            val contentLength = connection.contentLengthLong
            val expectedResponseBytes = expectedBytes - offset
            require(contentLength <= 0L || contentLength == expectedResponseBytes) {
                "Model host returned an unexpected content length"
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            if (append) {
                destination.inputStream().buffered(BUFFER_SIZE).use { existing ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = existing.read(buffer)
                        if (count < 0) break
                        if (count > 0) digest.update(buffer, 0, count)
                    }
                }
                total = offset
            } else {
                destination.delete()
            }
            BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                FileOutputStream(destination, append).use { fileOutput ->
                    BufferedOutputStream(fileOutput, BUFFER_SIZE).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            total += count
                            require(total <= expectedBytes) { "Download exceeded the pinned model size" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            onTransferProgress(completedBytesBefore + total, totalPackageBytes)
                            if (total % PROGRESS_INTERVAL < count) {
                                val fraction = (total.toDouble() / expectedBytes).toFloat().coerceIn(0f, 1f)
                                val progress = progressStart + progressSpan * fraction
                                _state.update { it.copy(downloading = true, progress = progress, status = label) }
                                onProgress(progress, label)
                            }
                        }
                        output.flush()
                        fileOutput.fd.sync()
                    }
                }
            }
            require(total == expectedBytes) {
                "Downloaded size mismatch: expected $expectedBytes, got $total"
            }
            val actualHash = digest.digest().toHex()
            if (!actualHash.equals(expectedSha256, ignoreCase = true)) {
                destination.delete()
                throw IOException("SHA-256 mismatch for downloaded SigLIP2 package component")
            }
        } catch (failure: Throwable) {
            // Preserve a bounded partial file only for retryable transport failures.
            // Oversized/corrupt payloads are never reused.
            if (destination.isFile && destination.length() > expectedBytes) destination.delete()
            throw failure
        } finally {
            if (activeConnection === connection) activeConnection = null
            connection.disconnect()
        }
    }

    /**
     * Follow redirects manually so a pinned HTTPS model URL can never be
     * downgraded to clear-text HTTP by its CDN or object-storage redirect.
     * The Range header is carried across each HTTPS hop unchanged.
     */
    private fun openHttpsFollowingRedirects(sourceUrl: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = sourceUrl
        var redirects = 0
        while (true) {
            val url = URL(currentUrl)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "Refusing a non-HTTPS SigLIP2 model URL"
            }
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "DirectorX-SigLIP2/1.0")
                if (rangeStart > 0L) setRequestProperty("Range", "bytes=$rangeStart-")
            }
            // Publish the connection before connect()/responseCode: both may block
            // while DNS, TLS, or a redirect is in flight. This lets the Settings
            // cancel action disconnect the actual in-progress request immediately.
            activeConnection = connection
            try {
                connection.connect()
                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (activeConnection === connection) activeConnection = null
                    if (location.isNullOrBlank()) {
                        throw IOException("SigLIP2 model host redirected without a Location header")
                    }
                    if (++redirects > 5) throw IOException("Too many redirects while downloading SigLIP2")
                    currentUrl = URL(url, location).toString()
                    continue
                }
                if (status == 416 && rangeStart > 0L) {
                    return connection
                }
                if (status !in 200..299) {
                    connection.disconnect()
                    if (activeConnection === connection) activeConnection = null
                    throw IOException("SigLIP2 model host returned HTTP $status")
                }
                return connection
            } catch (failure: Throwable) {
                connection.disconnect()
                if (activeConnection === connection) activeConnection = null
                throw failure
            }
        }
    }

    private suspend fun extractAndVerify(
        archive: File,
        destination: File,
        onProgress: (Float, String) -> Unit,
    ) {
        destination.deleteRecursively()
        require(destination.mkdirs() || destination.isDirectory) { "Could not create model staging directory" }
        ZipFile(archive).use { zip ->
            val entries = zip.entries().toList()
            val names = entries.map { it.name }
            require(names.size == 8 && names.toSet().size == names.size) {
                "SigLIP2 archive entry count or uniqueness check failed"
            }
            val expectedDirectories = setOf(
                "siglip2-onnx-w8a16/",
                "siglip2-onnx-w8a16/image_encoder_onnx/",
                "siglip2-onnx-w8a16/text_encoder_onnx/",
            )
            require(names.filter { it.endsWith("/") }.toSet() == expectedDirectories) {
                "SigLIP2 archive directory layout changed"
            }
            val fileEntries = entries.filterNot { it.isDirectory }
            require(fileEntries.map { it.name }.toSet() == EXPECTED_MEMBERS.keys) {
                "SigLIP2 archive contains unexpected or missing model files"
            }
            var extracted = 0L
            for (entry in fileEntries) {
                currentCoroutineContext().ensureActive()
                validateEntryName(entry.name)
                val expected = EXPECTED_MEMBERS.getValue(entry.name)
                require(entry.size == expected.bytes) { "Unexpected size for ${entry.name}" }
                val target = File(destination, entry.name)
                val root = destination.canonicalFile
                require(target.canonicalPath.startsWith(root.path + File.separator)) {
                    "Unsafe model archive entry path"
                }
                target.parentFile?.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                var written = 0L
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(target).use { fileOutput ->
                        BufferedOutputStream(fileOutput, BUFFER_SIZE).use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                written += count
                                require(written <= expected.bytes) { "Expanded model member exceeded its pinned size" }
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                            }
                            output.flush()
                            fileOutput.fd.sync()
                        }
                    }
                }
                require(written == expected.bytes && digest.digest().toHex().equals(expected.sha256, true)) {
                    "Model member checksum verification failed: ${entry.name}"
                }
                extracted += written
                val progress = (0.92f + 0.07f * extracted.toFloat() / MODEL_UNCOMPRESSED_BYTES).coerceIn(0.92f, 0.99f)
                _state.update { it.copy(progress = progress, status = "Verifying SigLIP2 model files") }
                onProgress(progress, "Verifying SigLIP2 model files")
            }
            require(extracted == MODEL_UNCOMPRESSED_BYTES) { "SigLIP2 extracted model size mismatch" }
        }
    }

    private fun installAtomically(staging: File, target: File) {
        previousInstallDir.deleteRecursively()
        if (target.exists()) {
            require(target.renameTo(previousInstallDir)) { "Could not stage the previous SigLIP2 installation" }
        }
        if (!staging.renameTo(target)) {
            if (previousInstallDir.exists()) previousInstallDir.renameTo(target)
            throw IOException("Could not atomically activate the verified SigLIP2 package")
        }
        previousInstallDir.deleteRecursively()
    }

    private fun verifyInstalledStructure(): Boolean {
        if (!markerFile.isFile || !File(installDir, "tokenizer.json").isFile) return false
        val marker = runCatching { markerFile.readText() }.getOrNull() ?: return false
        if (!marker.contains("archive_sha256=$ARCHIVE_SHA256") ||
            !marker.contains("tokenizer_sha256=$TOKENIZER_SHA256")) return false
        return EXPECTED_MEMBERS.all { (path, expected) ->
            val file = File(installDir, path)
            file.isFile && file.length() == expected.bytes
        } && File(installDir, "tokenizer.json").length() == TOKENIZER_BYTES
    }

    private fun verifyFile(file: File, expectedBytes: Long, expectedSha256: String) {
        require(file.isFile && file.length() == expectedBytes) { "SigLIP2 tokenizer size mismatch" }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(BUFFER_SIZE).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        require(digest.digest().toHex().equals(expectedSha256, true)) { "SigLIP2 tokenizer SHA-256 mismatch" }
    }

    private fun validateEntryName(name: String) {
        require(!name.startsWith("/") && !name.contains('\\') && !name.contains(':')) {
            "Unsafe SigLIP2 archive path"
        }
        val segments = name.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
            "Unsafe SigLIP2 archive path"
        }
    }

    private fun checkNetworkPolicy(wifiOnly: Boolean) {
        if (!wifiOnly) return
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivity.activeNetwork ?: throw IOException("No active network connection")
        val capabilities = connectivity.getNetworkCapabilities(network)
            ?: throw IOException("Could not inspect the active network")
        require(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            "Wi-Fi-only model downloads are enabled. Connect to an unmetered network and retry."
        }
    }

    private fun directoryBytes(directory: File): Long =
        if (!directory.exists()) 0L else directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun formatBytes(bytes: Long): String =
        String.format(java.util.Locale.ROOT, "%.2f GB", bytes / 1_000_000_000.0)

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private data class Member(val bytes: Long, val sha256: String)

    companion object {
        const val ARCHIVE_URL = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/siglip2/releases/v0.70.0/siglip2-onnx-w8a16.zip"
        const val ARCHIVE_BYTES = 1_379_668_374L
        const val ARCHIVE_SHA256 = "bc0706bfc4b4f3f05e3d9d2aa362bf72ef181e5b01979792904423e1503bbe69"
        const val TOKENIZER_URL = "https://huggingface.co/google/siglip2-base-patch16-224/resolve/02c35f2c035e0ed4a367fb10a892c1fe2a3f364e/tokenizer.json"
        const val TOKENIZER_BYTES = 34_363_039L
        const val TOKENIZER_SHA256 = "cb9140fae3ac5122c972d37adf83e1248471a38147ad76f8215c8872c6fd8322"
        const val REQUIRED_FREE_BYTES = 3_500_000_000L
        const val INSTALLED_BYTES = 1_535_352_798L
        private const val MODEL_UNCOMPRESSED_BYTES = 1_500_989_759L
        private const val BUFFER_SIZE = 1024 * 1024
        private const val PROGRESS_INTERVAL = 4L * 1024L * 1024L
        private val EXPECTED_MEMBERS = mapOf(
            "siglip2-onnx-w8a16/metadata.json" to Member(2_240L, "710b3d1dcf69fc39df2cc6994248a9d9e2422afb3aad17a9a09fc6b4aef59094"),
            "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.data" to Member(370_242_048L, "a42d1d3a7d24ce3edfdb1be41f5c17a3e3a699560ee1914c213c8cdbf1a7c912"),
            "siglip2-onnx-w8a16/image_encoder_onnx/image_encoder.onnx" to Member(278_353L, "3d5860b2f6cc26bd74b80775190bab1c2ff7433f41cb9d30a5f5d26fe4903308"),
            "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.onnx" to Member(256_814L, "a9187b77822b62ea38a8337b81230b94e990159adfd9f2f6b804425405764cf5"),
            "siglip2-onnx-w8a16/text_encoder_onnx/text_encoder.data" to Member(1_130_210_304L, "bfa3ac408ceff8870b2ae51a390958f2df8f6c66a54c08a7c4d4119469c36175"),
        )
    }
}
