package com.directorx.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * Guards the current model-registry index contract.
 *
 * Gamma intentionally no longer maintains the retired Beta-era active-AAR
 * inventory. Runtime model activation is controlled by AiToolRequirements and
 * checksum-pinned ModelFile declarations; this document describes provenance
 * and activation policy without implying that candidate models are shipped.
 */
class ModelRegistryDocumentationTest {

    @Test
    fun modelIndexExplainsCanonicalLocationsAndActivationEvidence() {
        val text = locateModelsDoc().readText()
        assertTrue(text.contains("## Canonical model locations"))
        assertTrue(text.contains("MADAM/models/GraniteTTM/"))
        assertTrue(text.contains("## Model activation record"))
        listOf(
            "immutable revision",
            "SHA-256",
            "Model-weight licence",
            "Input/output tensor contract",
            "target-device compatibility",
            "capability gate",
        ).forEach { requirement ->
            assertTrue("Model activation policy must include $requirement", text.contains(requirement, ignoreCase = true))
        }
        assertTrue(text.contains("does not establish that the model is installed"))
    }

    @Test
    fun everyRuntimeModelFileRequiresChecksumVerification() {
        val sourceDir = locateProjectFile("app/src/main/java")
        val specFiles = sourceDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "ModelDownloadManager.kt" }
            .filter { "ModelFile(" in it.readText() }
            .toList()

        assertFalse("Expected runtime ModelFile declarations", specFiles.isEmpty())
        val missingGuards = specFiles.filter { file ->
            val source = file.readText()
            "checksumRequired = true" !in source || "sha256 =" !in source
        }.map { it.relativeTo(sourceDir).path }
        assertTrue("Every runtime model must require SHA-256 verification: $missingGuards", missingGuards.isEmpty())
    }

    @Test
    fun yamnetClassMapMatchesItsPinnedRuntimeChecksum() {
        val classMap = locateProjectFile("Models/Audio/YAMNet/yamnet_class_map.csv")
        val digest = MessageDigest.getInstance("SHA-256")
        val actual = classMap.inputStream().buffered().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        assertEquals(YamnetEngine.LABELS_SHA256, actual)
        val installer = locateProjectFile("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt").readText()
        assertTrue(installer.contains(YamnetEngine.LABELS_SHA256))
    }

    @Test
    fun bundledModelInstallPublishesProgressAndUsesMetadataFastPath() {
        val installer = locateProjectFile(
            "app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt"
        ).readText()
        assertTrue(installer.contains("data class InstallProgress"))
        assertTrue(installer.contains("MutableStateFlow"))
        assertTrue(installer.contains("file.lastModified()"))
        assertTrue(installer.contains("file.length()"))
        assertTrue(installer.contains("markerFingerprint(root)"))
    }

    @Test
    fun projectStorageCountsBundledAndOwnerImportedGraniteModelFiles() {
        val viewModel = locateProjectFile(
            "app/src/main/java/com/directorx/editor/ui/settings/SettingsViewModel.kt"
        ).readText()
        val graniteEdit = locateProjectFile(
            "app/src/main/java/com/directorx/editor/ai/GraniteEditModel.kt"
        ).readText()
        val graniteTtm = locateProjectFile(
            "MADAM/platform/android/src/main/java/com/directorx/editor/engine/GraniteTtmForecaster.kt"
        ).readText()
        assertTrue(viewModel.contains("BundledModelAssets.installedBytes"))
        assertTrue(viewModel.contains("graniteEditModel.storageBytesOnDisk()"))
        assertTrue(viewModel.contains("graniteTtmForecaster.storageBytesOnDisk()"))
        assertTrue(graniteEdit.contains("modelFile.name}.installing"))
        assertTrue(graniteTtm.contains("manifest.installing"))
    }

    @Test
    fun everyAiToolHasAnExplicitRuntimeRequirementAndProvenance() {
        AiToolRequirements.Tool.entries.forEach { tool ->
            val requirement = AiToolRequirements.requirementFor(tool.toolId)
            assertNotNull("Missing requirement for ${tool.toolId}", requirement)
            assertTrue("Missing licence for ${tool.toolId}", requirement!!.license.isNotBlank())
            assertTrue("Missing source URL for ${tool.toolId}", !requirement.sourceUrl.isNullOrBlank())
            if (requirement.runtimeLocation == AiToolRequirements.Runtime.CLOUD) {
                assertTrue("Cloud tool ${tool.toolId} must require consent", requirement.requiresOptInConsent)
                assertTrue(
                    "Cloud tool ${tool.toolId} must not be marked locally ready",
                    requirement.availability == AiToolRequirements.Availability.DEPENDENCY_MISSING
                )
            }
        }
    }

    @Test
    fun modelIndexDoesNotClaimCataloguePresenceMeansRuntimeReadiness() {
        val text = locateModelsDoc().readText()
        assertTrue(text.contains("not evidence that a model is bundled"))
        assertTrue(text.contains("candidate"))
        assertTrue(text.contains("runtime-integrated"))
        assertTrue(text.contains("enabled"))
    }

    private fun locateModelsDoc(): File = locateProjectFile("docs/models.md")

    private fun locateProjectFile(relative: String): File {
        var directory = File("").absoluteFile
        repeat(6) {
            val candidate = File(directory, relative)
            if (candidate.exists()) return candidate
            directory = directory.parentFile ?: return@repeat
        }
        error("Could not locate $relative from the test working directory")
    }
}
