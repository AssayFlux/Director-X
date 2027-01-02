package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.work.workDataOf
import java.io.File

class ModelPackageRegistryTest {
    @Test
    fun packageIdsAreUniqueAndHavePositiveSizeEstimates() {
        val ids = ModelPackageRegistry.PACKAGES.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.containsAll(setOf("lama", "udnie", "rife", "upscale", "modnet", "siglip2")))
        assertTrue(ModelPackageRegistry.PACKAGES.all { it.expectedBytes > 0L && it.label.isNotBlank() })
    }


    @Test
    fun freshWorkWithoutProgressDoesNotReuseThePreviousDownloadCounters() {
        val emptyProgress = workDataOf()
        assertEquals(0f, ModelPackageRegistry.progressValue(emptyProgress, 0.75f, true), 0f)
        assertEquals(0.75f, ModelPackageRegistry.progressValue(emptyProgress, 0.75f, false), 0f)
        assertEquals(0L, ModelPackageRegistry.downloadedBytesValue(emptyProgress, 500L, true))
        assertEquals(500L, ModelPackageRegistry.downloadedBytesValue(emptyProgress, 500L, false))

        val currentProgress = workDataOf(
            ModelPackageRegistry.KEY_PROGRESS to 0.25f,
            ModelPackageRegistry.KEY_BYTES_DOWNLOADED to 125L,
        )
        assertEquals(0.25f, ModelPackageRegistry.progressValue(currentProgress, 0.75f, true), 0f)
        assertEquals(125L, ModelPackageRegistry.downloadedBytesValue(currentProgress, 500L, true))
    }

    @Test
    fun progressPublicationIsThrottledButAlwaysPublishesCompletion() {
        assertTrue(
            !ModelPackageRegistry.shouldPublishProgress(
                nowMs = 100L,
                lastUpdateMs = 0L,
                downloadedBytes = 128L * 1024L,
                lastDownloadedBytes = 0L,
                progress = 0.1f,
            )
        )
        assertTrue(
            ModelPackageRegistry.shouldPublishProgress(
                nowMs = 100L,
                lastUpdateMs = 0L,
                downloadedBytes = 256L * 1024L,
                lastDownloadedBytes = 0L,
                progress = 0.1f,
            )
        )
        assertTrue(
            ModelPackageRegistry.shouldPublishProgress(
                nowMs = 250L,
                lastUpdateMs = 0L,
                downloadedBytes = 1L,
                lastDownloadedBytes = 0L,
                progress = 0.1f,
            )
        )
        assertTrue(
            ModelPackageRegistry.shouldPublishProgress(
                nowMs = 1L,
                lastUpdateMs = 0L,
                downloadedBytes = 1L,
                lastDownloadedBytes = 0L,
                progress = 1f,
            )
        )
    }

    @Test
    fun modelDownloadsDeclareTheAndroidDataSyncForegroundServiceType() {
        val repositoryRoot = generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate the Android application manifest")
        val worker = File(
            repositoryRoot,
            "app/src/main/java/com/directorx/editor/engine/ModelPackageDownloadWorker.kt",
        ).readText()
        val manifest = File(repositoryRoot, "app/src/main/AndroidManifest.xml").readText()

        assertTrue(worker.contains("ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"))
        assertTrue(
            Regex("android.permission.FOREGROUND_SERVICE_DATA_SYNC[^>]*").find(manifest)
                ?.value?.contains("maxSdkVersion") == false,
        )
        assertTrue(manifest.contains("androidx.work.impl.foreground.SystemForegroundService"))
        assertTrue(manifest.contains("android:foregroundServiceType=\"dataSync\""))
    }

    @Test
    fun processRestoredModelDownloadsUseTheHiltWorkerFactory() {
        val repositoryRoot = generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate the Android application manifest")
        val application = File(
            repositoryRoot,
            "app/src/main/java/com/directorx/editor/DirectorXApp.kt",
        ).readText()
        val manifest = File(repositoryRoot, "app/src/main/AndroidManifest.xml").readText()
        val worker = File(
            repositoryRoot,
            "app/src/main/java/com/directorx/editor/engine/ModelPackageDownloadWorker.kt",
        ).readText()

        assertTrue(application.contains("Configuration.Provider"))
        assertTrue(application.contains(".setWorkerFactory(workerFactory)"))
        assertTrue(manifest.contains("androidx.work.WorkManagerInitializer"))
        assertTrue(manifest.contains("tools:node=\"remove\""))
        assertTrue(worker.contains("@HiltWorker"))
    }

    @Test
    fun everyPackageHasAStableDistinctWorkName() {
        val names = ModelPackageRegistry.PACKAGES.map { ModelPackageRegistry.workName(it.id) }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.startsWith(ModelPackageRegistry.WORK_PREFIX) })
    }
}
