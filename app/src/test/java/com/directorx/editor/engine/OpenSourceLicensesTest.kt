package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OpenSourceLicensesTest {
    @Test
    fun registryIsNotEmptyAndEveryNoticeHasRequiredDisplayFields() {
        assertTrue(OpenSourceLicenses.notices.isNotEmpty())

        OpenSourceLicenses.notices.forEach { notice ->
            assertFalse(notice.name.isBlank())
            assertFalse(notice.version.isBlank())
            assertFalse(notice.artifact.isBlank())
            assertFalse(notice.licenseName.isBlank())
            assertFalse(notice.licenseText.isBlank())
            assertFalse(notice.licenseUrl.isBlank())
            assertFalse(notice.projectUrl.isBlank())
        }
    }

    @Test
    fun registryContainsReleaseNoticeObligationDependencies() {
        assertNotNull(OpenSourceLicenses.noticeForArtifact("io.github.kaleyravideo:android-deepfilternet"))
    }

    @Test
    fun noticeVersionsComeFromTheCapabilityRegistry() {
        CapabilityRegistry.notices.forEach { curated ->
            val current = OpenSourceLicenses.noticeForArtifact(curated.artifact)
            assertNotNull(current)
            assertEquals(curated.version, current!!.version)
        }
        assertEquals("5.5.0", OpenSourceLicenses.noticeForArtifact("com.squareup.okhttp3:okhttp")?.version)
        assertEquals("3.5.0", OpenSourceLicenses.noticeForArtifact("io.coil-kt.coil3:coil-compose")?.version)
        assertEquals("1.0.0", OpenSourceLicenses.noticeForArtifact("com.google.mediapipe:tasks-vision")?.version)
        assertEquals("2.60.1", OpenSourceLicenses.noticeForArtifact("com.google.dagger:hilt-android")?.version)
    }

    @Test
    fun generatedRuntimeInventoryAndVendoredNativeNoticesAreCovered() {
        val generatedArtifacts = RuntimeOpenSourceLicensesGenerated.notices.map { it.artifact }

        assertEquals(generatedArtifacts.size, generatedArtifacts.distinct().size)
        // The generated Kotlin inventory intentionally covers releaseRuntimeClasspath only.
        // Vendored native notices are maintained as reviewed upstream licence files, not
        // fabricated Maven-style runtime coordinates.
        assertTrue(generatedArtifacts.none { it.startsWith("native:") })
        assertTrue(RuntimeOpenSourceLicensesGenerated.notices.count { !it.artifact.startsWith("native:") } >= 200)
        RuntimeOpenSourceLicensesGenerated.notices.forEach { generated ->
            assertNotNull(OpenSourceLicenses.noticeForArtifact(generated.artifact))
        }

        val repositoryRoot = generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "Licences/Upstream").isDirectory }
            ?: error("Could not locate the vendored upstream licence inventory")
        val nativeLicences = File(repositoryRoot, "Licences/Upstream")
        assertTrue("The upstream licence index must be present", File(nativeLicences, "UPSTREAM_LICENSES.md").isFile)
        val upstreamLicenceText = File(nativeLicences, "UPSTREAM_LICENSES.md").readText()
        listOf(
            "libass 0.17.4",
            "FreeType 2.13.3",
            "FriBidi 1.0.16",
            "HarfBuzz 10.2.0",
            "HarfBuzz bundled UCDN",
        ).forEach { component ->
            assertTrue("Missing upstream licence text for $component", upstreamLicenceText.contains(component))
        }
        val legalFiles = nativeLicences.walkTopDown()
            .filter { file ->
                file.isFile && Regex("(?i)(license|licence|copying|copyright|notice)").containsMatchIn(file.name)
            }
            .count()
        assertTrue("Vendored native projects must retain their own licence/notice files", legalFiles >= 15)
    }

    @Test
    fun capabilityRegistrySeparatesReachabilityFromPublicStatus() {
        val objectRemoval = requireNotNull(CapabilityRegistry.capabilityFor("object_removal"))

        assertEquals("available", objectRemoval.status)
        assertEquals("model_gated", objectRemoval.reachability)
        assertEquals("available", requireNotNull(CapabilityRegistry.capabilityFor("audio_denoise")).status)
    }

    @Test
    fun requiredApacheDependenciesAreMarkedApacheLicensed() {
        val apacheArtifacts = listOf(
            "com.google.mediapipe:tasks-vision",
            "com.google.ai.edge.litert:litert",
            "com.airbnb.android:lottie-compose",
            "com.squareup.okhttp3:okhttp",
            "io.github.kaleyravideo:android-deepfilternet",
        )

        apacheArtifacts.forEach { artifact ->
            val notice = OpenSourceLicenses.noticeForArtifact(artifact)
            assertNotNull(notice)
            assertTrue(notice!!.licenseName.contains("Apache", ignoreCase = true))
        }
    }

    @Test
    fun sourceAvailabilityIsScopedToBundledNativeComponents() {
        // LGPL native libraries need an explicit corresponding-source path.
        // This is not a legacy wrapper offer: it is required distribution
        // information for the FFmpeg/FriBidi runtime and the pinned shaper source.
        val sourceAvailabilityArtifacts = OpenSourceLicenses.dependenciesWithSourceOffers()
            .map { it.artifact }
            .toSet()

        assertEquals(
            "Source offers must match the artifact IDs in CapabilityRegistryGenerated",
            setOf(
                "native:libavfilter.so",
                "native:libfribidi.so",
                "native:static:libharfbuzz.a",
            ),
            sourceAvailabilityArtifacts,
        )
        assertTrue(
            OpenSourceLicenses.dependenciesWithSourceOffers()
                .all { it.artifact.startsWith("native:") },
        )
    }
}
