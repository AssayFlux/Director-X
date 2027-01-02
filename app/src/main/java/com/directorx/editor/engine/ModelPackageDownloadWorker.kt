package com.directorx.editor.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

object ModelPackageRegistry {
    data class Package(val id: String, val label: String, val expectedBytes: Long)
    const val WORK_PREFIX = "directorx-ai-package-"
    const val KEY_PACKAGE_ID = "package_id"
    const val KEY_WIFI_ONLY = "wifi_only"
    const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
    const val KEY_TOTAL_BYTES = "total_bytes"
    const val KEY_PROGRESS = "progress"
    const val KEY_SPEED_BPS = "speed_bytes_per_second"
    const val KEY_ETA_SECONDS = "eta_seconds"
    const val KEY_ERROR = "error"
    const val KEY_CURRENT_FILE = "current_file"
    val PACKAGES = listOf(
        Package("lama", "LaMa-Dilated object removal", 182_781_794L),
        Package("udnie", "Udnie style transfer", 6_728_029L),
        Package("rife", "RIFE 4.9 frame interpolation", 21_458_882L),
        Package("upscale", "Real-ESRGAN x4plus", 67_160_311L),
        Package("modnet", "MODNet portrait matting", 6_950_000L),
        Package("siglip2", "SigLIP2 model and tokenizer", Siglip2ModelPackageManager.ARCHIVE_BYTES + Siglip2ModelPackageManager.TOKENIZER_BYTES),
    )
    fun workName(id: String): String = WORK_PREFIX + id
    fun packageFor(id: String): Package? = PACKAGES.firstOrNull { it.id == id }
}

@HiltWorker
class ModelPackageDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val inpaintingEngine: InpaintingEngine,
    private val styleTransferEngine: StyleTransferEngine,
    private val frameInterpolationEngine: FrameInterpolationEngine,
    private val upscaleEngine: UpscaleEngine,
    private val videoMattingEngine: VideoMattingEngine,
    private val siglip2ModelPackageManager: Siglip2ModelPackageManager,
    private val siglip2RuntimeInstaller: Siglip2RuntimeInstaller,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ModelPackageRegistry.KEY_PACKAGE_ID)
            ?: return Result.failure(workDataOf(ModelPackageRegistry.KEY_ERROR to "Missing model package ID"))
        val pkg = ModelPackageRegistry.packageFor(id)
            ?: return Result.failure(workDataOf(ModelPackageRegistry.KEY_ERROR to "Unknown model package: $id"))
        val wifiOnly = inputData.getBoolean(ModelPackageRegistry.KEY_WIFI_ONLY, true)
        val notificationId = 71_000 + id.hashCode().and(0x7fff)
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "directorx_model_downloads"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channel, "AI model downloads", NotificationManager.IMPORTANCE_LOW))
        }
        setForeground(ForegroundInfo(notificationId, notification(pkg, 0L, pkg.expectedBytes, channel)))
        // Do not erase WorkManager's persisted progress on retry. The download
        // managers publish the retained partial byte count before issuing a Range
        // request, so Settings can restore the real transfer position.
        if (runAttemptCount == 0) {
            setProgress(
                workDataOf(
                    ModelPackageRegistry.KEY_BYTES_DOWNLOADED to 0L,
                    ModelPackageRegistry.KEY_TOTAL_BYTES to pkg.expectedBytes,
                    ModelPackageRegistry.KEY_PROGRESS to 0f,
                    ModelPackageRegistry.KEY_SPEED_BPS to 0L,
                    ModelPackageRegistry.KEY_ETA_SECONDS to -1L,
                )
            )
        }
        val startedAt = SystemClock.elapsedRealtime()
        var previousBytes = 0L
        var previousTime = startedAt
        var hasReportedTransferBaseline = false
        var speed = 0L
        var lastNotification = 0L
        var lastTotalBytes = pkg.expectedBytes
        val report: (Long, Long, String?) -> Unit = { bytes, totalBytes, currentFile ->
            val total = totalBytes.coerceAtLeast(1L)
            val downloaded = bytes.coerceIn(0L, total)
            lastTotalBytes = total
            val progress = (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            val now = SystemClock.elapsedRealtime()
            // The first callback may include bytes retained from a prior process.
            // Establish a baseline instead of reporting those old bytes as new network speed.
            val delta = if (hasReportedTransferBaseline) {
                (downloaded - previousBytes).coerceAtLeast(0L)
            } else {
                0L
            }
            val elapsed = (now - previousTime).coerceAtLeast(1L)
            if (delta > 0L) speed = delta * 1_000L / elapsed
            previousBytes = downloaded
            previousTime = now
            hasReportedTransferBaseline = true
            val eta = if (speed > 0L) (total - downloaded) / speed else -1L
            setProgressAsync(
                workDataOf(
                    ModelPackageRegistry.KEY_BYTES_DOWNLOADED to downloaded,
                    ModelPackageRegistry.KEY_TOTAL_BYTES to total,
                    ModelPackageRegistry.KEY_PROGRESS to progress,
                    ModelPackageRegistry.KEY_SPEED_BPS to speed,
                    ModelPackageRegistry.KEY_ETA_SECONDS to eta,
                    ModelPackageRegistry.KEY_CURRENT_FILE to (currentFile ?: pkg.label),
                )
            )
            if (now - lastNotification >= 1_000L) {
                manager.notify(notificationId, notification(pkg, downloaded, total, channel))
                lastNotification = now
            }
        }
        return try {
            val success = when (id) {
                "lama" -> inpaintingEngine.downloadModel(wifiOnly = wifiOnly, onTransferProgress = { p -> report(p.downloadedBytes, p.totalBytes, p.currentFileName) })
                "udnie" -> styleTransferEngine.downloadStyle(StyleTransferEngine.StylePreset.UDNIE, wifiOnly = wifiOnly, onTransferProgress = { p -> report(p.downloadedBytes, p.totalBytes, p.currentFileName) })
                "rife" -> frameInterpolationEngine.downloadModel(wifiOnly = wifiOnly, onTransferProgress = { p -> report(p.downloadedBytes, p.totalBytes, p.currentFileName) })
                "upscale" -> upscaleEngine.downloadModel(wifiOnly = wifiOnly, onTransferProgress = { p -> report(p.downloadedBytes, p.totalBytes, p.currentFileName) })
                "modnet" -> videoMattingEngine.downloadModel(wifiOnly = wifiOnly, onTransferProgress = { p -> report(p.downloadedBytes, p.totalBytes, p.currentFileName) })
                "siglip2" -> {
                    if (!siglip2ModelPackageManager.isInstalled()) {
                        siglip2ModelPackageManager.install(
                            wifiOnly = wifiOnly,
                            onTransferProgress = { bytes, total -> report(bytes, total, "SigLIP2 model and tokenizer") },
                        )
                    }
                    siglip2RuntimeInstaller.refresh()
                    if (siglip2RuntimeInstaller.state.value.providerReady) {
                        siglip2RuntimeInstaller.validateModelInference(
                            siglip2ModelPackageManager.modelRootPath(),
                            siglip2ModelPackageManager.tokenizerPath(),
                        )
                    }
                    true
                }
                else -> false
            }
            if (success) {
                report(lastTotalBytes, lastTotalBytes, null)
                Result.success()
            } else {
                if (runAttemptCount < 2) Result.retry() else Result.failure(workDataOf(ModelPackageRegistry.KEY_ERROR to "Download or checksum verification failed for ${pkg.label}"))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLog.e("ModelPackageDownloadWorker", "Package download failed: $id", failure)
            if (runAttemptCount < 2) Result.retry() else Result.failure(workDataOf(ModelPackageRegistry.KEY_ERROR to (failure.message ?: "Model package download failed")))
        }
    }

    private fun notification(pkg: ModelPackageRegistry.Package, bytes: Long, total: Long, channel: String) =
        NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${pkg.label}")
            .setContentText("${formatBytes(bytes)} / ${formatBytes(total)}")
            .setProgress(100, ((bytes.toDouble() / total.coerceAtLeast(1L)) * 100.0).toInt().coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun formatBytes(bytes: Long): String =
        if (bytes < 1_000_000L) "${bytes / 1_000L} KB"
        else String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
}
