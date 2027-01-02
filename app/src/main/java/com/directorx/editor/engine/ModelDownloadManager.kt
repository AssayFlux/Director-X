package com.directorx.editor.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import android.os.storage.StorageManager
import com.directorx.editor.engine.AppLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class ModelDownloadManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val productHealthLedger: ProductHealthLedger?,
    private val connectivityObserver: ConnectivityObserver,
) {

    /** Compatibility constructor for isolated engine tests and device fixtures. */
    constructor(appContext: Context) : this(
        appContext = appContext,
        productHealthLedger = null,
        connectivityObserver = ConnectivityObserver(appContext),
    )

    data class ModelFile(
        val url: String,
        val targetFile: File,
        val minimumBytes: Long,
        val estimatedBytes: Long = minimumBytes,
        /** Hard transfer and storage ceiling. Downloads abort before writing byte maxBytes + 1. */
        val maxBytes: Long,
        val displayName: String = targetFile.name,
        // Optional lowercase hex SHA-256 of the expected file. When set, the
        // download is verified before being moved into place — a length-only
        // check is not enough for model assets we re-use across releases.
        val sha256: String? = null,
        // Fail closed when an engine marks its model as activation-critical.
        // Future registries may still stage exploratory downloads without a
        // hash, but active model paths must opt into this guard.
        val checksumRequired: Boolean = false
    )

    data class TransferProgress(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val currentFileName: String? = null,
    )

    data class DownloadResult(
        val downloadedBytes: Long,
        val reusedBytes: Long,
        val filesReady: Int
    )

    /**
     * Thrown when the active network is metered and the caller required
     * Wi-Fi-only. Surface to the user with a "switch to Wi-Fi or override"
     * prompt — never silently fall back to mobile data for a 100 MB model.
     */
    class MeteredNetworkException(message: String) : IOException(message)

    /** Raised before any transfer when the device has no validated internet path. */
    class OfflineNetworkException(message: String) : IOException(message)

    suspend fun downloadFiles(
        files: List<ModelFile>,
        totalEstimateBytes: Long = estimateTotalBytes(files),
        connectTimeoutMs: Int = 30_000,
        readTimeoutMs: Int = 60_000,
        wifiOnly: Boolean = false,
        onTransferProgress: (TransferProgress) -> Unit = {},
        onProgress: (Float) -> Unit = {},
    ): DownloadResult {
        productHealthLedger?.record(HealthEvent.MODEL_DOWNLOAD_ATTEMPT)
        return try {
            withContext(Dispatchers.IO) {
                require(files.isNotEmpty()) { "At least one model file is required" }
                validateRequests(files)

                // Hash each installed model at most once per request. Large ONNX
                // assets can be hundreds of MiB; validating twice on the all-cached
                // path needlessly doubles disk I/O every time a feature is opened.
                val validatedFiles = files.map { request ->
                    request to isValidModelFile(
                        file = request.targetFile,
                        minimumBytes = request.minimumBytes,
                        expectedSha256 = request.sha256,
                        requireChecksum = request.checksumRequired,
                    )
                }
                val missingFiles = validatedFiles.filterNot { it.second }.map { it.first }
                val needsNetwork = missingFiles.isNotEmpty()
                // Cached model files require no additional storage. For partial
                // installs, budget only the assets that still need downloading.
                if (needsNetwork) ensureStorageAvailable(missingFiles, appContext)
                if (needsNetwork && !isNetworkAvailable()) {
                    throw OfflineNetworkException(
                        "A validated internet connection is required to download models"
                    )
                }
                if (needsNetwork && wifiOnly && isMeteredNetwork()) {
                    throw MeteredNetworkException(
                        "Wi-Fi-only is enabled and the active network is metered or unavailable"
                    )
                }

                var completedEstimateBytes = 0L
                var downloadedBytes = 0L
                var reusedBytes = 0L
                var filesReady = 0
                val missingEstimateBytes = missingFiles.fold(0L) { total, request ->
                    saturatingAdd(total, request.estimatedBytes.coerceAtLeast(request.minimumBytes))
                }
                // Progress describes the bytes still to transfer, not already
                // bundled/cached files. Otherwise a tokenizer-only repair can
                // appear 98% complete before its first network byte arrives.
                val safeTotal = missingEstimateBytes.takeIf { it > 0L }
                    ?: totalEstimateBytes.coerceAtLeast(1L)

                validatedFiles.forEach { (request, isValid) ->
                    coroutineContext.ensureActive()
                    val estimatedBytes = request.estimatedBytes.coerceAtLeast(request.minimumBytes)
                    if (isValid) {
                        reusedBytes = saturatingAdd(reusedBytes, request.targetFile.length())
                        filesReady++
                        return@forEach
                    }

                    val result = downloadOne(
                        request = request,
                        completedEstimateBytes = completedEstimateBytes,
                        safeTotalBytes = safeTotal,
                        connectTimeoutMs = connectTimeoutMs,
                        readTimeoutMs = readTimeoutMs,
                        onProgress = onProgress,
                        onTransferProgress = { currentBytes ->
                            onTransferProgress(TransferProgress(downloadedBytes + currentBytes, safeTotal, request.displayName))
                        },
                    )
                    downloadedBytes = saturatingAdd(downloadedBytes, result.actualBytes)
                    completedEstimateBytes = saturatingAdd(completedEstimateBytes, estimatedBytes)
                    filesReady++
                    onProgress((completedEstimateBytes.toFloat() / safeTotal).coerceIn(0f, 0.99f))
                }

                onProgress(1f)
                onTransferProgress(TransferProgress(downloadedBytes, safeTotal, null))
                DownloadResult(
                    downloadedBytes = downloadedBytes,
                    reusedBytes = reusedBytes,
                    filesReady = filesReady
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            productHealthLedger?.record(HealthEvent.MODEL_DOWNLOAD_FAILED)
            throw error
        }
    }

    /**
     * Delete a previously-downloaded model file and any sibling `.tmp` artifacts
     * left behind by an interrupted download. Returns true if the target file
     * existed and was removed; false if it was already absent.
     */
    fun removeModel(targetFile: File): Boolean {
        val canonical = targetFile.absoluteFile
        val parent = canonical.parentFile
        parent?.listFiles { f ->
            f.name.startsWith("${canonical.name}.") && f.name.endsWith(".tmp")
        }?.forEach { runCatching { it.delete() } }
        parent?.let { File(it, "${canonical.name}.resume.meta").delete() }
        return if (canonical.exists()) canonical.delete() else false
    }

    /**
     * Bulk variant of [removeModel] for callers that group several files behind
     * a single feature ("remove all SAM 2 weights"). Returns the count actually
     * deleted so the UI can confirm "freed N files".
     */
    fun removeModels(targetFiles: List<File>): Int =
        targetFiles.count { removeModel(it) }

    /**
     * Total bytes on disk for a set of model files. Useful for "X uses Y MB"
     * disclosures next to a Remove button.
     */
    fun installedBytes(targetFiles: List<File>): Long =
        targetFiles.sumOf { if (it.isFile) it.length() else 0L }

    /**
     * True when the active network is metered or unavailable. Public so callers
     * can disable a download button preemptively rather than waiting for an
     * exception mid-flow.
     */
    fun isMeteredNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(active) ?: return true
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return true
        // NET_CAPABILITY_NOT_METERED is set on Wi-Fi/Ethernet that the user hasn't
        // marked as metered. Cellular and metered Wi-Fi both lack it.
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** True only when a model transfer has a validated internet path to use. */
    fun isNetworkAvailable(): Boolean = connectivityObserver.isOnline.value

    private suspend fun downloadOne(
        request: ModelFile,
        completedEstimateBytes: Long,
        safeTotalBytes: Long,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        onProgress: (Float) -> Unit,
        onTransferProgress: (Long) -> Unit,
    ): SingleDownloadResult {
        val targetDir = request.targetFile.absoluteFile.parentFile
            ?: throw IOException("No parent directory for ${request.targetFile.absolutePath}")
        if (!targetDir.exists() && !targetDir.mkdirs() && !targetDir.exists()) {
            throw IOException("Failed to create model directory: ${targetDir.absolutePath}")
        }

        // A deterministic staging name survives WorkManager retries and process death.
        // It is never visible as an installed model until the complete file is verified
        // and atomically moved to targetFile.
        val partialFile = File(targetDir, "${request.targetFile.name}.resume.tmp")
        val metadataFile = File(targetDir, "${request.targetFile.name}.resume.meta")
        if (partialFile.exists() && partialFile.length() > request.maxBytes) {
            partialFile.delete()
            metadataFile.delete()
        }

        var resumeMetadata = readResumeMetadata(metadataFile, request.url)
        var offset = if (partialFile.isFile && resumeMetadata != null) partialFile.length() else 0L
        if (offset == 0L) {
            partialFile.delete()
            metadataFile.delete()
        }
        val knownCompletedLength = resumeMetadata?.totalBytes
        if (offset > 0L && knownCompletedLength != null && offset == knownCompletedLength) {
            val completeAndValid = runCatching {
                validateDownloadedFile(partialFile, request.minimumBytes, knownCompletedLength, request.displayName)
                if (request.sha256 != null) {
                    val actualHash = sha256OfCancellable(partialFile)
                    check(actualHash == request.sha256.lowercase()) { "Checksum mismatch for ${request.displayName}" }
                }
            }.isSuccess
            if (completeAndValid) {
                syncFileData(partialFile)
                coroutineContext.ensureActive()
                moveFileReplacing(partialFile, request.targetFile)
                metadataFile.delete()
                onTransferProgress(offset)
                onProgress(((completedEstimateBytes + request.estimatedBytes).toDouble() / safeTotalBytes).toFloat().coerceIn(0f, 1f))
                return SingleDownloadResult(actualBytes = offset)
            }
            partialFile.delete()
            metadataFile.delete()
            resumeMetadata = null
            offset = 0L
        }
        if (offset > 0L) {
            onTransferProgress(offset)
            val totalForProgress = (resumeMetadata?.totalBytes ?: request.maxBytes).coerceAtLeast(1L)
            val ratio = offset.toDouble() / totalForProgress.toDouble()
            val estimated = (ratio * request.estimatedBytes).toLong().coerceIn(0L, request.estimatedBytes)
            onProgress(
                ((completedEstimateBytes.toDouble() + estimated.toDouble()) / safeTotalBytes.toDouble())
                    .toFloat().coerceIn(0f, 0.99f)
            )
        }
        var connection: HttpURLConnection? = null
        var preservePartialOnFailure = true
        try {
            connection = openHttpsFollowingRedirects(
                initialUrl = request.url,
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                displayName = request.displayName,
                rangeStart = offset.takeIf { it > 0L },
                ifRange = resumeMetadata?.validator,
            )

            var responseCode = connection.responseCode
            // Some object stores reject a stale range after the object changes.
            // Discard that prefix and make one clean request rather than appending
            // bytes from a different representation.
            if (offset > 0L && responseCode == RANGE_NOT_SATISFIABLE) {
                connection.disconnect()
                connection = openHttpsFollowingRedirects(
                    initialUrl = request.url,
                    connectTimeoutMs = connectTimeoutMs,
                    readTimeoutMs = readTimeoutMs,
                    displayName = request.displayName,
                    rangeStart = null,
                )
                partialFile.delete()
                metadataFile.delete()
                resumeMetadata = null
                offset = 0L
                responseCode = connection.responseCode
            } else if (offset > 0L && responseCode == HttpURLConnection.HTTP_OK) {
                // Range unsupported: the server returned the full representation.
                // Truncate the partial before writing; never append a full body.
                partialFile.delete()
                metadataFile.delete()
                resumeMetadata = null
                offset = 0L
            }

            val contentRange = connection.getHeaderField("Content-Range")
            val totalBytes = if (responseCode == HttpURLConnection.HTTP_PARTIAL) {
                try {
                    validateContentRange(contentRange, offset).also { total ->
                        val savedTotal = resumeMetadata?.totalBytes
                        if (savedTotal != null && savedTotal > 0L && savedTotal != total) {
                            throw IOException("Resumed model size changed for ${request.displayName}")
                        }
                    }
                } catch (invalidRange: IOException) {
                    partialFile.delete()
                    metadataFile.delete()
                    throw invalidRange
                }
            } else {
                connection.contentLengthLong.takeIf { it > 0L }
            }
            if (responseCode == HttpURLConnection.HTTP_PARTIAL && offset == 0L) {
                partialFile.delete()
                metadataFile.delete()
                throw IOException("Unexpected partial response for ${request.displayName}")
            }
            if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_PARTIAL) {
                partialFile.delete()
                metadataFile.delete()
                throw IOException("Unexpected HTTP $responseCode for ${request.displayName}")
            }
            try {
                validateDeclaredLength(totalBytes ?: -1L, request.maxBytes, request.displayName)
            } catch (oversized: IOException) {
                partialFile.delete()
                metadataFile.delete()
                throw oversized
            }
            if (totalBytes != null && offset >= totalBytes) {
                partialFile.delete()
                throw IOException("Saved partial is not resumable for ${request.displayName}")
            }

            val responseValidator = strongResumeValidator(connection)
            if (offset > 0L && responseValidator != null && responseValidator != resumeMetadata?.validator) {
                partialFile.delete()
                metadataFile.delete()
                throw IOException("Remote model validator changed during resume for ${request.displayName}")
            }
            val effectiveValidator = if (offset > 0L) resumeMetadata?.validator else responseValidator
            if (effectiveValidator != null) {
                writeResumeMetadata(metadataFile, request.url, effectiveValidator, totalBytes)
                resumeMetadata = ResumeMetadata(effectiveValidator, totalBytes)
            } else {
                // No validator means a later retry must start over rather than
                // risk joining bytes from different model revisions.
                metadataFile.delete()
            }

            val remainingLimit = (request.maxBytes - offset).coerceAtLeast(1L)
            val progressLength = totalBytes ?: request.maxBytes
            val addedBytes = BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                writeDownloadTemp(
                    tempFile = partialFile,
                    input = input,
                    maxBytes = remainingLimit,
                    append = offset > 0L,
                ) { copied ->
                    val cumulativeBytes = offset + copied
                    onTransferProgress(cumulativeBytes)
                    val ratio = cumulativeBytes.toDouble() / progressLength.coerceAtLeast(1L).toDouble()
                    val downloadedEstimate = (ratio * request.estimatedBytes)
                        .toLong()
                        .coerceIn(0L, request.estimatedBytes)
                    val progress = (completedEstimateBytes.toDouble() + downloadedEstimate.toDouble()) /
                        safeTotalBytes.toDouble()
                    onProgress(progress.toFloat().coerceIn(0f, 0.99f))
                }
            }

            // From this point onward, an invalid completed representation must
            // be discarded; only transport interruptions retain the partial file.
            preservePartialOnFailure = false
            validateDownloadedFile(
                file = partialFile,
                minimumBytes = request.minimumBytes,
                expectedBytes = totalBytes,
                displayName = request.displayName
            )
            if (request.sha256 != null) {
                val actualHash = sha256OfCancellable(partialFile)
                val expected = request.sha256.lowercase()
                if (actualHash != expected) {
                    throw IOException(
                        "Checksum mismatch for ${request.displayName}: expected $expected, got $actualHash"
                    )
                }
            }
            syncFileData(partialFile)
            coroutineContext.ensureActive()
            moveFileReplacing(partialFile, request.targetFile)
            metadataFile.delete()
            return SingleDownloadResult(actualBytes = offset + addedBytes)
        } catch (cancelled: CancellationException) {
            // Keep the fsynced prefix for the next unique-work retry/reschedule.
            throw cancelled
        } catch (error: Exception) {
            val invalidPayload = error.message?.let { message ->
                message.contains("exceeded the", ignoreCase = true) ||
                    message.contains("larger than the", ignoreCase = true) ||
                    message.contains("incomplete", ignoreCase = true) ||
                    message.contains("empty", ignoreCase = true) ||
                    message.contains("smaller than expected", ignoreCase = true) ||
                    message.contains("Checksum mismatch", ignoreCase = true) ||
                    message.contains("validator changed", ignoreCase = true) ||
                    message.contains("size changed", ignoreCase = true)
            } == true
            if (!preservePartialOnFailure || invalidPayload) {
                partialFile.delete()
                metadataFile.delete()
            }
            throw error
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Open a connection to [initialUrl], following 3xx redirects manually and
     * re-validating that every hop is HTTPS. When [rangeStart] is non-null, the
     * same byte-range request is applied to each redirect hop.
     */
    private fun openHttpsFollowingRedirects(
        initialUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        displayName: String,
        rangeStart: Long? = null,
        ifRange: String? = null,
    ): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            if (!currentUrl.startsWith("https://")) {
                throw IOException("Refusing non-HTTPS URL for $displayName")
            }
            val c = URL(currentUrl).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.setRequestProperty("User-Agent", USER_AGENT)
            rangeStart?.let { c.setRequestProperty("Range", "bytes=$it-") }
            ifRange?.let { c.setRequestProperty("If-Range", it) }
            try {
                c.connect()
                val code = c.responseCode
                if (code in 300..399) {
                    val location = c.getHeaderField("Location")
                    c.disconnect()
                    if (location.isNullOrBlank()) throw IOException("Redirect without Location for $displayName")
                    if (++redirects > MAX_REDIRECTS) throw IOException("Too many redirects for $displayName")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                if (code !in 200..299 && code != RANGE_NOT_SATISFIABLE) {
                    throw IOException("HTTP $code for $displayName")
                }
                return c
            } catch (failure: Throwable) {
                c.disconnect()
                throw failure
            }
        }
    }

    internal data class ResumeMetadata(val validator: String, val totalBytes: Long?)

    private data class SingleDownloadResult(val actualBytes: Long)

    companion object {
        private const val BUFFER_SIZE = 8192
        private const val MAX_REDIRECTS = 5
        private const val RANGE_NOT_SATISFIABLE = 416
        private val CONTENT_RANGE_REGEX = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)")
        private const val STORAGE_HEADROOM_BYTES = 16L * 1024L * 1024L
        private val USER_AGENT = "Director X/${com.directorx.editor.DirectorXApp.VERSION.removePrefix("v")}"

        internal fun estimateTotalBytes(files: List<ModelFile>): Long {
            return files.fold(0L) { total, request ->
                saturatingAdd(total, request.estimatedBytes.coerceAtLeast(request.minimumBytes).coerceAtLeast(1L))
            }
        }

        private fun saturatingAdd(left: Long, right: Long): Long =
            if (right > Long.MAX_VALUE - left) Long.MAX_VALUE else left + right

        internal fun readResumeMetadata(file: File, expectedUrl: String): ResumeMetadata? =
            runCatching {
                if (!file.isFile) return null
                val properties = Properties()
                file.inputStream().use(properties::load)
                if (properties.getProperty("url") != expectedUrl) return null
                val validator = properties.getProperty("validator")?.takeIf { it.isNotBlank() } ?: return null
                val total = properties.getProperty("totalBytes")?.toLongOrNull()
                ResumeMetadata(validator, total)
            }.getOrNull()

        internal fun writeResumeMetadata(file: File, url: String, validator: String, totalBytes: Long?) {
            val properties = Properties().apply {
                setProperty("url", url)
                setProperty("validator", validator)
                totalBytes?.let { setProperty("totalBytes", it.toString()) }
            }
            val temporary = File(file.parentFile, file.name + ".tmp")
            java.io.FileOutputStream(temporary).use { output ->
                properties.store(output, "Director X model download resume metadata")
                output.fd.sync()
            }
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temporary.delete()
            }
        }

        private fun strongResumeValidator(connection: HttpURLConnection): String? {
            val etag = connection.getHeaderField("ETag")?.trim()
            if (!etag.isNullOrBlank() && !etag.startsWith("W/", ignoreCase = true)) return etag
            return connection.getHeaderField("Last-Modified")?.trim()?.takeIf { it.isNotBlank() }
        }
        internal fun validateContentRange(contentRange: String?, expectedStart: Long): Long {
            val match = CONTENT_RANGE_REGEX.matchEntire(contentRange.orEmpty())
                ?: throw IOException("Invalid Content-Range response")
            val start = match.groupValues[1].toLongOrNull()
                ?: throw IOException("Invalid Content-Range start")
            val end = match.groupValues[2].toLongOrNull()
                ?: throw IOException("Invalid Content-Range end")
            val total = match.groupValues[3].toLongOrNull()
                ?: throw IOException("Invalid Content-Range total")
            if (start != expectedStart || end < start || total <= end) {
                throw IOException("Server returned a mismatched byte range")
            }
            return total
        }

        internal fun validateDeclaredLength(serverLength: Long, maxBytes: Long, displayName: String) {
            if (serverLength > maxBytes) {
                throw IOException(
                    "Model download is larger than the ${maxBytes}-byte limit: $displayName"
                )
            }
        }

        internal suspend fun writeDownloadTemp(
            tempFile: File,
            input: InputStream,
            maxBytes: Long,
            append: Boolean = false,
            onBytesCopied: (Long) -> Unit = {}
        ): Long {
            require(maxBytes > 0L) { "maxBytes must be positive" }
            require(!append || tempFile.isFile) { "Cannot append without a saved partial file" }
            val output = java.io.FileOutputStream(tempFile, append)
            var copied = 0L
            try {
                output.buffered().use { buffered ->
                    copied = copyWithByteCeiling(input, buffered, maxBytes, onBytesCopied)
                    buffered.flush()
                }
                // Persist the prefix before WorkManager can be stopped or the process killed.
                java.io.RandomAccessFile(tempFile, "rw").use { it.fd.sync() }
                return copied
            } catch (failure: Throwable) {
                // Preserve a bounded prefix on transport failure/cancellation.
                // The caller deletes it when length, range or checksum validation fails.
                runCatching { output.close() }
                runCatching { java.io.RandomAccessFile(tempFile, "rw").use { it.fd.sync() } }
                throw failure
            }
        }

        internal suspend fun copyWithByteCeiling(
            input: InputStream,
            output: OutputStream,
            maxBytes: Long,
            onBytesCopied: (Long) -> Unit = {}
        ): Long {
            require(maxBytes > 0L) { "maxBytes must be positive" }
            val buffer = ByteArray(BUFFER_SIZE)
            var copied = 0L
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                if (read.toLong() > maxBytes - copied) {
                    throw IOException("Model download exceeded the $maxBytes-byte limit")
                }
                output.write(buffer, 0, read)
                copied += read
                onBytesCopied(copied)
            }
            return copied
        }

        /**
         * A model is considered valid when the file exists, meets the minimum
         * byte threshold, and (if a checksum was declared) matches it. Without
         * the checksum gate, a partial-but-large-enough download from a prior
         * crash would be accepted and surface as a corrupt-model crash later.
         *
         * On checksum mismatch we delete the corrupt file before returning false
         * so a subsequent retry doesn't waste a SHA-256 pass over the same bad
         * bytes on every isValidModelFile() call (this method is hot — called
         * from every downloadFiles() invocation and every Whisper init).
         *
         * R5.9b — When [requireChecksum] is true, a null [expectedSha256] is a
         * **failure**, not a pass-through. Callers that distribute models from
         * potentially-tampered sources (Hugging Face, GitHub release assets)
         * should pass `requireChecksum = true` on the first-use verification
         * call so a missing SHA-256 in the registry blocks the load instead
         * of silently trusting the bytes.
         */
        internal fun isValidModelFile(
            file: File,
            minimumBytes: Long,
            expectedSha256: String? = null,
            requireChecksum: Boolean = false,
        ): Boolean {
            if (!file.isFile || file.length() < minimumBytes) return false
            if (expectedSha256 == null) {
                if (requireChecksum) {
                    AppLog.w(
                        "ModelDownloadManager",
                        "Checksum verification required but no SHA-256 recorded for ${file.name}; " +
                            "treating as invalid (R5.9b)"
                    )
                    return false
                }
                return true
            }
            val actual = runCatching { sha256Of(file) }.getOrNull() ?: return false
            if (actual == expectedSha256.lowercase()) return true
            AppLog.w(
                "ModelDownloadManager",
                "Checksum mismatch for ${file.name} — deleting corrupt cached file"
            )
            runCatching { file.delete() }
            return false
        }

        /**
         * Explicit first-run verification entry point (R5.9b). Callers invoke
         * this once per app launch for each model they intend to load, with
         * `requireChecksum = true` to fail-closed when the registry hasn't
         * recorded a SHA-256 yet. Returns true iff the file is present,
         * meets the minimum size, AND matches the recorded SHA-256.
         */
        fun verifyChecksumOrDelete(
            file: File,
            minimumBytes: Long,
            expectedSha256: String?,
        ): Boolean = isValidModelFile(
            file = file,
            minimumBytes = minimumBytes,
            expectedSha256 = expectedSha256,
            requireChecksum = true,
        )

        /** Counts the published model plus interrupted atomic-download staging files. */
        internal fun diskBytesIncludingStaging(targetFile: File): Long {
            val published = if (targetFile.isFile) targetFile.length() else 0L
            val parent = targetFile.absoluteFile.parentFile
            val staged = parent?.listFiles()?.asSequence()
                ?.filter { it.isFile && it.name.startsWith(targetFile.name + ".") && it.name.endsWith(".tmp") }
                ?.sumOf { it.length() } ?: 0L
            return if (Long.MAX_VALUE - published < staged) Long.MAX_VALUE else published + staged
        }

        internal fun validateDownloadedFile(
            file: File,
            minimumBytes: Long,
            expectedBytes: Long?,
            displayName: String
        ) {
            if (!file.isFile || file.length() <= 0L) {
                throw IOException("Downloaded model is empty: $displayName")
            }
            if (expectedBytes != null && file.length() != expectedBytes) {
                throw IOException("Downloaded model is incomplete: $displayName")
            }
            if (file.length() < minimumBytes) {
                throw IOException("Downloaded model is smaller than expected: $displayName")
            }
        }

        private fun validateRequests(files: List<ModelFile>) {
            val targets = hashSetOf<String>()
            files.forEach { request ->
                require(request.url.startsWith("https://")) {
                    "Model downloads must use HTTPS: ${request.displayName}"
                }
                require(request.minimumBytes > 0L) {
                    "Model minimum size must be positive: ${request.displayName}"
                }
                require(request.maxBytes >= request.minimumBytes) {
                    "Model maximum size must cover its minimum: ${request.displayName}"
                }
                require(request.estimatedBytes in request.minimumBytes..request.maxBytes) {
                    "Model estimate must be between minimum and maximum: ${request.displayName}"
                }
                request.sha256?.let { hash ->
                    require(hash.length == 64 && hash.all { it.isHexDigit() }) {
                        "SHA-256 must be 64 hex characters: ${request.displayName}"
                    }
                }
                require(!request.checksumRequired || request.sha256 != null) {
                    "Checksum is required but missing for ${request.displayName}"
                }
                val canonicalTarget = request.targetFile.absoluteFile.canonicalPath
                require(targets.add(canonicalTarget)) {
                    "Duplicate model target: ${request.targetFile.absolutePath}"
                }
            }
        }

        private fun ensureStorageAvailable(files: List<ModelFile>, context: Context) {
            val missing = files.filterNot {
                isValidModelFile(
                    file = it.targetFile,
                    minimumBytes = it.minimumBytes,
                    expectedSha256 = it.sha256,
                    requireChecksum = it.checksumRequired,
                )
            }
            if (missing.isEmpty()) return

            // Model packs commonly span several subdirectories on the same
            // app volume. Check the aggregate required bytes against the most
            // restrictive target volume, not each directory's free space in
            // isolation (which could approve two 1 GB downloads with only
            // 1.5 GB free).
            val neededBytes = missing.fold(0L) { total, request ->
                val parent = request.targetFile.absoluteFile.parentFile
                val partial = parent?.let { File(it, "${request.targetFile.name}.resume.tmp") }
                // Existing staging bytes already occupy storage even when their
                // validator is stale and the downloader must discard/restart them.
                val stagedBytes = if (partial != null && partial.isFile &&
                    partial.length() <= request.maxBytes) partial.length() else 0L
                saturatingAdd(total, (request.maxBytes - stagedBytes).coerceAtLeast(0L))
            }
            val existingRoots = missing.mapNotNull { request ->
                var root: File? = request.targetFile.absoluteFile.parentFile
                while (root != null && !root.isDirectory) root = root.parentFile
                root
            }.distinctBy { it.canonicalPath }
            if (existingRoots.isEmpty()) return
            val storageManager = context.getSystemService(StorageManager::class.java)
            val requiredWithHeadroom = saturatingAdd(neededBytes, STORAGE_HEADROOM_BYTES)
            val filesRoot = context.filesDir.canonicalPath
            val cacheRoot = context.cacheDir.canonicalPath
            val targetsUseInternalStorage = existingRoots.all { root ->
                val path = root.canonicalPath
                path == filesRoot || path.startsWith(filesRoot + File.separator) ||
                    path == cacheRoot || path.startsWith(cacheRoot + File.separator)
            }
            // Every current model package is app-private. UUID_DEFAULT identifies
            // the internal volume that hosts filesDir/cacheDir; use per-path StatFs
            // only if a future package targets another volume.
            val allocatableBytes = if (targetsUseInternalStorage) {
                runCatching {
                    storageManager?.getAllocatableBytes(StorageManager.UUID_DEFAULT)
                }.getOrNull()
            } else null
            val limitingAllocatableBytes = allocatableBytes ?: existingRoots.minOf { root ->
                runCatching { StatFs(root.absolutePath).availableBytes }.getOrDefault(0L)
            }
            if (limitingAllocatableBytes < requiredWithHeadroom) {
                throw IOException("Not enough free storage for the complete model download set")
            }
        }

        /** SHA-256 of a newly downloaded model, with cancellation between disk reads. */
        private suspend fun sha256OfCancellable(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHexString()
        }

        private fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHexString()
        }

        private fun ByteArray.toHexString(): String = buildString(size * 2) {
            for (b in this@toHexString) {
                val v = b.toInt() and 0xff
                append(HEX_DIGITS[v ushr 4])
                append(HEX_DIGITS[v and 0x0f])
            }
        }

        private fun Char.isHexDigit(): Boolean =
            this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

        private val HEX_DIGITS = "0123456789abcdef".toCharArray()
    }
}
