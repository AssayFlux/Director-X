package com.directorx.editor.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
                if (needsNetwork) ensureStorageAvailable(missingFiles)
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
            f.name.startsWith("${canonical.name}.") &&
                (f.name.endsWith(".tmp") || f.name.endsWith(".download.part"))
        }?.forEach { runCatching { it.delete() } }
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

        // Stable sibling partial file survives worker/process interruption. It is
        // never exposed as the installed model; only a fully verified file is renamed.
        val tempFile = File(targetDir, "${request.targetFile.name}.download.part")
        var offset = if (tempFile.isFile) tempFile.length() else 0L
        if (offset > request.maxBytes) {
            tempFile.delete()
            offset = 0L
        }
        // Publish the persisted prefix immediately so Settings restores an accurate
        // byte count while the server is negotiating the resumed HTTP request.
        if (offset > 0L) {
            onTransferProgress(offset)
            val resumedEstimate = (offset.toDouble() / request.estimatedBytes.coerceAtLeast(1L).toDouble() *
                request.estimatedBytes.toDouble()).toLong().coerceIn(0L, request.estimatedBytes)
            val resumedProgress = (completedEstimateBytes.toDouble() + resumedEstimate.toDouble()) /
                safeTotalBytes.toDouble()
            onProgress(resumedProgress.toFloat().coerceIn(0f, 0.99f))
        }

        val connection = try {
            openHttpsFollowingRedirects(
                initialUrl = request.url,
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                displayName = request.displayName,
                rangeStart = offset.takeIf { it > 0L },
            )
        } catch (error: Exception) {
            throw error
        }

        try {
            val responseCode = connection.responseCode
            // A 206 response tells us the complete object length even when the
            // origin omits Content-Length. Keep that authoritative length through
            // the copy so a truncated, unhashed response cannot be published.
            var expectedObjectBytes: Long? = null
            val append = when {
                offset > 0L && responseCode == HttpURLConnection.HTTP_PARTIAL -> {
                    val header = connection.getHeaderField("Content-Range")
                    val match = header?.let {
                        Regex("^bytes (\\d+)-(\\d+)/(\\d+)$").matchEntire(it.trim())
                    }
                    val rangeStart = match?.groupValues?.get(1)?.toLongOrNull()
                    val rangeEnd = match?.groupValues?.get(2)?.toLongOrNull()
                    val rangeTotal = match?.groupValues?.get(3)?.toLongOrNull()
                    if (rangeStart != offset || rangeTotal == null ||
                        rangeEnd != rangeTotal - 1L ||
                        rangeTotal < request.minimumBytes || rangeTotal > request.maxBytes) {
                        // Discard an unusable partial so the WorkManager retry falls
                        // back to a clean full GET instead of repeating a bad range.
                        tempFile.delete()
                        throw IOException("Server returned an invalid byte range for ${request.displayName}")
                    }
                    expectedObjectBytes = rangeTotal
                    true
                }
                responseCode == HttpURLConnection.HTTP_OK -> {
                    // Server does not support byte ranges: restart from byte zero.
                    offset = 0L
                    tempFile.delete()
                    false
                }
                responseCode == 416 && offset >= request.minimumBytes && offset <= request.maxBytes -> {
                    val unsatisfiedRange = connection.getHeaderField("Content-Range")
                    val completeLength = unsatisfiedRange?.let {
                        Regex("^bytes \\*/(\\d+)$").matchEntire(it.trim())?.groupValues?.get(1)?.toLongOrNull()
                    } ?: throw IOException("HTTP 416 response omitted a valid complete-length Content-Range")
                    val actual = tempFile.length()
                    if (completeLength != actual) {
                        tempFile.delete()
                        throw IOException("Persisted partial length does not match the server object")
                    }
                    validateDownloadedFile(tempFile, request.minimumBytes, actual, request.displayName)
                    val expected = request.sha256
                    if (expected != null && sha256OfCancellable(tempFile) != expected.lowercase()) {
                        tempFile.delete()
                        throw IOException("Checksum mismatch for ${request.displayName}")
                    }
                    syncFileData(tempFile)
                    coroutineContext.ensureActive()
                    moveFileReplacing(tempFile, request.targetFile)
                    return SingleDownloadResult(actualBytes = actual)
                }
                else -> throw IOException("HTTP $responseCode for ${request.displayName}")
            }

            val responseLength = connection.contentLengthLong
            validateDeclaredLength(
                responseLength,
                (request.maxBytes - offset).coerceAtLeast(1L),
                request.displayName,
            )
            expectedObjectBytes?.let { completeLength ->
                require(responseLength <= 0L || responseLength == completeLength - offset) {
                    "Resumed response length does not match Content-Range for ${request.displayName}"
                }
            }
            // Prefer the authoritative object length from Content-Range when
            // the origin uses chunked transfer and omits Content-Length.
            val progressLength = expectedObjectBytes
                ?: (offset + responseLength).takeIf { responseLength > 0L }
                ?: request.maxBytes
            val output = java.io.FileOutputStream(tempFile, append).buffered()
            val copiedFromResponse = try {
                BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                    output.use { sink ->
                        copyWithByteCeiling(input, sink, (request.maxBytes - offset).coerceAtLeast(1L)) { copied ->
                            val totalCopied = offset + copied
                            onTransferProgress(totalCopied)
                            val ratio = totalCopied.toDouble() / progressLength.coerceAtLeast(1L).toDouble()
                            val downloadedEstimate = (ratio * request.estimatedBytes)
                                .toLong().coerceIn(0L, request.estimatedBytes)
                            val progress = (completedEstimateBytes.toDouble() + downloadedEstimate.toDouble()) /
                                safeTotalBytes.toDouble()
                            onProgress(progress.toFloat().coerceIn(0f, 0.99f))
                        }
                    }
                }
            } catch (failure: Exception) {
                throw failure
            }
            val actualBytes = offset + copiedFromResponse
            expectedObjectBytes?.let { completeLength ->
                if (actualBytes != completeLength) {
                    throw IOException(
                        "Resumed download ended at $actualBytes bytes; Content-Range requires $completeLength bytes"
                    )
                }
            }
            validateDownloadedFile(
                file = tempFile,
                minimumBytes = request.minimumBytes,
                expectedBytes = (offset + responseLength).takeIf { responseLength > 0L },
                displayName = request.displayName,
            )
            if (request.sha256 != null) {
                val actualHash = sha256OfCancellable(tempFile)
                val expected = request.sha256.lowercase()
                if (actualHash != expected) {
                    tempFile.delete()
                    throw IOException(
                        "Checksum mismatch for ${request.displayName}: expected $expected, got $actualHash"
                    )
                }
            }
            syncFileData(tempFile)
            coroutineContext.ensureActive()
            moveFileReplacing(tempFile, request.targetFile)
            return SingleDownloadResult(actualBytes = actualBytes)
        } catch (e: Exception) {
            // Keep a bounded partial for transient failures. Invalid or oversized
            // payloads are discarded by the explicit validation paths above.
            if (tempFile.isFile && tempFile.length() > request.maxBytes) tempFile.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Open a connection to [initialUrl], following 3xx redirects manually and
     * re-validating that every hop is HTTPS. Returns a connected connection whose
     * response is 2xx (including 206 for a valid range request). The caller owns disconnecting it.
     */
    private fun openHttpsFollowingRedirects(
        initialUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        displayName: String,
        rangeStart: Long? = null,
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
            // Byte ranges must address the exact stored representation. Avoid
            // transparent gzip/br encoding changing the response byte offsets.
            c.setRequestProperty("Accept-Encoding", "identity")
            if (rangeStart != null && rangeStart > 0L) {
                c.setRequestProperty("Range", "bytes=$rangeStart-")
            }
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
            // A 416 response is meaningful for a resumed transfer whose
            // persisted partial may already contain the complete object. Let
            // downloadOne verify its pinned size/hash before publishing it.
            if (code == 416 && rangeStart != null) return c
            if (code !in 200..299) {
                c.disconnect()
                throw IOException("HTTP $code for $displayName")
            }
            return c
        }
    }

    private data class SingleDownloadResult(val actualBytes: Long)

    companion object {
        private const val BUFFER_SIZE = 8192
        private const val MAX_REDIRECTS = 5
        private const val STORAGE_HEADROOM_BYTES = 16L * 1024L * 1024L
        private val USER_AGENT = "Director X/${com.directorx.editor.DirectorXApp.VERSION.removePrefix("v")}"

        internal fun estimateTotalBytes(files: List<ModelFile>): Long {
            return files.fold(0L) { total, request ->
                saturatingAdd(total, request.estimatedBytes.coerceAtLeast(request.minimumBytes).coerceAtLeast(1L))
            }
        }

        private fun saturatingAdd(left: Long, right: Long): Long =
            if (right > Long.MAX_VALUE - left) Long.MAX_VALUE else left + right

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
            onBytesCopied: (Long) -> Unit = {}
        ): Long {
            require(maxBytes > 0L) { "maxBytes must be positive" }
            var copied = 0L
            try {
                tempFile.outputStream().buffered().use { output ->
                    copied = copyWithByteCeiling(input, output, maxBytes, onBytesCopied)
                }
                return copied
            } catch (failure: Throwable) {
                tempFile.delete()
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
                ?.filter {
                    it.isFile && it.name.startsWith(targetFile.name + ".") &&
                        (it.name.endsWith(".tmp") || it.name.endsWith(".download.part"))
                }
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

        private fun ensureStorageAvailable(files: List<ModelFile>) {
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
                // A persisted .download.part already occupies this volume. Budget
                // only the remaining transfer bytes, not the whole object again.
                val partial = File(
                    request.targetFile.absoluteFile.parentFile,
                    "${request.targetFile.name}.download.part",
                )
                val persistedBytes = if (partial.isFile) partial.length().coerceIn(0L, request.maxBytes) else 0L
                saturatingAdd(total, request.maxBytes - persistedBytes)
            }
            val existingRoots = missing.mapNotNull { request ->
                var root: File? = request.targetFile.absoluteFile.parentFile
                while (root != null && !root.isDirectory) root = root.parentFile
                root
            }.distinctBy { it.canonicalPath }
            if (existingRoots.isEmpty()) return
            val limitingUsableBytes = existingRoots.minOf { it.usableSpace }
            val requiredWithHeadroom = saturatingAdd(neededBytes, STORAGE_HEADROOM_BYTES)
            if (limitingUsableBytes < requiredWithHeadroom) {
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
