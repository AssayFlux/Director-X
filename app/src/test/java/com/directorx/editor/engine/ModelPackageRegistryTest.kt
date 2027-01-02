package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
        assertTrue(manifest.contains('android:foregroundServiceType="dataSync"'))
    }

    @Test
    fun everyPackageHasAStableDistinctWorkName() {
        val names = ModelPackageRegistry.PACKAGES.map { ModelPackageRegistry.workName(it.id) }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.startsWith(ModelPackageRegistry.WORK_PREFIX) })
    }
}
