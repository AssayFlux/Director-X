package com.directorx.editor

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Locks the tracked-file set so cross-project artefacts can't sneak into git.
 *
 * Context: the working tree on contributor machines may contain leftover docs
 * from sibling projects (most notably HostShield's DNS/blocklist research). They
 * are correctly gitignored, but a contributor running `git add -A` without
 * looking could still slip them in. This test runs `git ls-files` and fails if
 * any tracked path matches the forbidden patterns.
 *
 * This test is a no-op when `git` is not on PATH (e.g. unusual CI environments)
 * so it never blocks builds for the wrong reason.
 */
class TrackedFilesAuditTest {

    @Test
    fun trackedFilesDoNotIncludeCrossProjectPollution() {
        val repoRoot = locateRepoRoot()
            ?: error(
                "Could not locate the repository root. The audit walks up from the " +
                    "test working directory looking for the .git folder; adjust this " +
                    "resolver if the repo layout moves."
            )
        val tracked = gitLsFiles(repoRoot) ?: run {
            assumeTrue("git command unavailable; skipping tracked-files audit", false)
            return
        }

        val offenders = tracked.filter { path ->
            FORBIDDEN_PREFIXES.any { path.startsWith(it) }
        }

        assertTrue(
            "Tracked files include cross-project pollution. The following paths " +
                "must not be committed to Director X — they belong to a sibling project " +
                "(HostShield) and are blocked by .gitignore for that reason. Either " +
                "delete the file from the working tree or run `git rm --cached <path>`. " +
                "Offenders: $offenders",
            offenders.isEmpty()
        )
    }

    /**
     * Sanity check: the public local-build/release contract files must remain tracked.
     * MADAM retains its subsystem documentation and model records; upstream sources retain their own documentation and licence notices;
     * Gamma's native integration records are approved engineering documentation.
     */
    @Test
    fun requiredPublicFilesRemainTracked() {
        val repoRoot = locateRepoRoot() ?: return
        val tracked = gitLsFiles(repoRoot)?.toSet() ?: run {
            assumeTrue("git command unavailable; skipping tracked-docs audit", false)
            return
        }

        val missing = REQUIRED_TRACKED.filterNot { it in tracked }
        assertTrue(
            "Required public files must stay tracked. Missing: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun markdownDocsStayLocalExceptReadme() {
        val repoRoot = locateRepoRoot() ?: return
        val tracked = gitLsFiles(repoRoot) ?: run {
            assumeTrue("git command unavailable; skipping tracked-markdown audit", false)
            return
        }

        // Public release documents, Gamma integration records, MADAM subsystem
        // documentation, per-project legal records, native-module READMEs, asset guidance,
        // and vendored upstream documentation are approved tracked Markdown.
        // Private planning notes outside these explicit project-owned locations
        // remain local-only.
        val releaseContractMarkdown = setOf(
            "docs/USER_FEATURES_AND_WORKFLOWS.md",
            "docs/SYSTEM_ARCHITECTURE.md",
            "docs/SABNAM_AI_EDITING.md",
            "docs/MEDIA_MODELS_AND_ASSETS.md",
            "docs/LICENSING_ATTRIBUTION_AND_NOTICES.md",
            "docs/SECURITY_PRIVACY_AND_DATA.md",
            "docs/BUILD_TEST_AND_RELEASE.md",
            "docs/ENGINEERING_OPERATIONS.md",
            "agents.md",
            "README.md",
            "Acknowledgements/README.md",
            "Acknowledgements/Upstream/README.md",
            "Acknowledgements/Models/README.md",
            "Notices/README.md",
            "Notices/Upstream/README.md",
            "Notices/Models/README.md",
            "Licences/README.md",
            "Licences/Upstream/README.md",
            "Licences/Upstream/Submodules/README.md",
            "Licences/Models/README.md",
            "Acknowledgements/DirectorX/ACKNOWLEDGEMENT.md",
            "Notices/DirectorX/NOTICE.md",
            "MADAM/README.md",
            "MADAM/models/GraniteTTM/README.md",
            "MADAM/models/GraniteTTM/INFERENCE.md",
            "Models/README.md",
            "app/src/main/cpp/README.md",
            "docs/README.md",
            "docs/security/README.md",
            "docs/AI_EDITING_THREE_PHASE_IMPLEMENTATION.md",
            "Models/INCOMING_MODEL_ASSETS.md",
            "VERSIONING.md",
            "docs/AUTONOMOUS_AI_EDITING_INTEGRATION_PLAN.md",
            "docs/VERSIONING.md",
            "docs/ai-director-language-model.md",
            "docs/offline-model-pack.md",
            "docs/CURRENT_STATUS.md",
            "docs/AI_MODEL_NOTICES.md",
            "docs/ANDROID_UPLOAD_SIGNING_KEY_RECORD.md",
            "docs/FIREBASE_BACKEND_SETUP.md",
            "docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md",
            "docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md",
            "docs/LICENSING_STATUS.md",
            "docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md",
            "docs/PRODUCTION_RELEASE_RIGHTS_GATE.md",
            "docs/REPOSITORY_AUDIT_ALPHA.md",
            "docs/DEPENDENCY_INVENTORY_ALPHA.md",
            "docs/SABNAM.md",
            "docs/PLAY_STORE_AAB_RELEASE.md",
            "docs/SECRET_CODE_ADMIN_GUIDE.md",
            "docs/ffmpeg-native-promotion.md",
            "docs/appearance-customization-phase-0-audit.md",
            "docs/appearance-customization-phase-1.md",
            "docs/appearance-customization-phase-2.md",
            "docs/appearance-customization-phase-3.md",
            "docs/appearance-customization-phase-4.md",
            "docs/appearance-customization-phase-5.md",
            "docs/appearance-customization-stage-6.md",
            "docs/models.md",
            "docs/models/granite-ttm-r2.md",
            "docs/models/granite-ttm-r2.md",
            "docs/models/granite-ttm-r2.md",
            "docs/play-data-safety.md",
            "docs/privacy-policy.md",
            "docs/GAMMA-IMPLEMENTATION-AUDIT.md",
            "docs/GAMMA-INTEGRATION-ARCHITECTURE.md",
            "docs/MOLI_PHASE_THREE.md",
            "docs/model-assets-integration.md",
            "docs/moli-phase-three.md",
            "docs/moli-sage-granite.md",
            "docs/GAMMA_INTEGRATION_ARCHITECTURE.md",
            "Assets/README.md",
            "docs/architecture/engine-orchestration.md",
            "docs/architecture/repository-integration.md",
            "docs/development/repository-workflows.md",
            "docs/integrations/android-engine.md",
            "docs/integrations/worker-backends.md",
            "docs/models/README.md",
            "Models/Speech/SherpaTts/Kokoro/README.md",
            "Models/Language/Granite3.3-2B-Instruct/MODEL-PROVENANCE.md",
            "Models/Language/Granite3.3-2B-Instruct/VERIFIED-UPSTREAM.md",
            "docs/AI_EDITING_PHASE3.md",
            "docs/security/deployment-isolation.md",
            "docs/security/engine-security.md",
            "docs/AI_EDITING_PHASE2.md",
            "docs/AI_EDITING_THREE_PHASE_IMPLEMENTATION.md",
            "engine/README.md",
            "engine/core/README.md",
            "engine/host/README.md",
            "Assets/README.md",
            "Models/INCOMING_MODEL_ASSETS.md",
            "Models/Language/Granite3.3-2B-Instruct/MODEL-PROVENANCE.md",
            "Models/Language/Granite3.3-2B-Instruct/VERIFIED-UPSTREAM.md",
            "Models/README.md",
            "Models/Speech/SherpaTts/Kokoro/README.md",
            "VERSIONING.md",
            "agents.md",
            "app/src/main/cpp/README.md",
            "docs/AI_EDITING_PHASE2.md",
            "docs/AI_EDITING_PHASE3.md",
            "docs/AI_EDITING_THREE_PHASE_IMPLEMENTATION.md",
            "docs/AI_MODEL_NOTICES.md",
            "docs/ANDROID_UPLOAD_SIGNING_KEY_RECORD.md",
            "docs/AUTONOMOUS_AI_EDITING_INTEGRATION_PLAN.md",
            "docs/CURRENT_STATUS.md",
            "docs/DEPENDENCY_INVENTORY_ALPHA.md",
            "docs/FIREBASE_BACKEND_SETUP.md",
            "docs/GAMMA-INTEGRATION-ARCHITECTURE.md",
            "docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md",
            "docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md",
            "docs/LICENSING_STATUS.md",
            "docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md",
            "docs/MOLI_PHASE_THREE.md",
            "docs/PLAY_STORE_AAB_RELEASE.md",
            "docs/PRODUCTION_RELEASE_RIGHTS_GATE.md",
            "docs/PROJECT_LICENSING_DECISIONS.md",
            "docs/README.md",
            "docs/REPOSITORY_AUDIT_ALPHA.md",
            "docs/SABNAM.md",
            "docs/SECRET_CODE_ADMIN_GUIDE.md",
            "docs/VERSIONING.md",
            "docs/ai-director-language-model.md",
            "docs/architecture/engine-orchestration.md",
            "docs/architecture/repository-integration.md",
            "docs/development/repository-workflows.md",
            "docs/ffmpeg-native-promotion.md",
            "docs/integrations/android-engine.md",
            "docs/integrations/worker-backends.md",
            "docs/model-assets-integration.md",
            "docs/models.md",
            "docs/models/README.md",
            "docs/models/granite-ttm-r2.md",
            "docs/moli-phase-three.md",
            "docs/moli-sage-granite.md",
            "docs/offline-model-pack.md",
            "docs/play-data-safety.md",
            "docs/privacy-policy.md",
            "docs/security/README.md",
            "docs/security/deployment-isolation.md",
            "docs/security/engine-security.md",
            "engine/README.md",
            "engine/core/README.md",
            "engine/host/README.md",
        )
        val approvedMarkdownPrefixes = listOf(
            "MADAM/",
            "Licences/",
            "Acknowledgements/",
            "Notices/",
            "third_party/",
        )
        val trackedPrivateMarkdown = tracked.filter { path ->
            path.endsWith(".md") &&
                path !in releaseContractMarkdown &&
                approvedMarkdownPrefixes.none(path::startsWith)
        }

        assertTrue(
            "Only approved release, integration, and vendored-upstream Markdown may be tracked; " +
                "private planning docs must stay local-only. Tracked private markdown: $trackedPrivateMarkdown",
            trackedPrivateMarkdown.isEmpty()
        )
    }

    @Test
    fun githubAutomationFilesStayUntracked() {
        val repoRoot = locateRepoRoot() ?: return
        val tracked = gitLsFiles(repoRoot) ?: run {
            assumeTrue("git command unavailable; skipping GitHub automation audit", false)
            return
        }

        val offenders = tracked.filter { path ->
            path !in APPROVED_AUTOMATION_FILES &&
                (FORBIDDEN_AUTOMATION_PREFIXES.any { path.startsWith(it) } ||
                    path in FORBIDDEN_AUTOMATION_FILES)
        }

        assertTrue(
            "Director X only tracks approved local CI automation. Unapproved GitHub workflow, " +
                "Dependabot, and Renovate files must not be tracked. Offenders: $offenders",
            offenders.isEmpty()
        )
    }

    @Test
    fun applicationSourcesDoNotUseGlobalScope() {
        val repoRoot = locateRepoRoot() ?: return
        val sourceRoot = File(repoRoot, "app/src/main/java")
        val offenders = sourceRoot
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file -> file.readText().contains("GlobalScope") }
            .map { file -> file.relativeTo(repoRoot).invariantSeparatorsPath }
            .toList()

        assertTrue(
            "Application source must use lifecycle-owned CoroutineScope instances " +
                "instead of GlobalScope. Offenders: $offenders",
            offenders.isEmpty()
        )
    }

    private fun gitLsFiles(repoRoot: File): List<String>? {
        return try {
            val process = ProcessBuilder("git", "ls-files")
                .directory(repoRoot)
                .redirectErrorStream(false)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readLines() }
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                null
            } else if (process.exitValue() != 0) {
                null
            } else {
                output.filter { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun locateRepoRoot(): File? {
        val userDir = System.getProperty("user.dir") ?: return null
        var dir: File? = File(userDir).absoluteFile
        repeat(6) {
            val current = dir ?: return null
            if (File(current, ".git").exists()) return current
            dir = current.parentFile
        }
        return null
    }

    companion object {
        private val FORBIDDEN_PREFIXES = listOf(
            "HostShield",
            "research/",
        )

        private val FORBIDDEN_AUTOMATION_PREFIXES = listOf(
            ".github/workflows/",
        )

        private val FORBIDDEN_AUTOMATION_FILES = setOf(
            "renovate.json",
        )

        private val APPROVED_AUTOMATION_FILES = setOf(
            ".github/dependabot.yml",
            ".github/workflows/android-jvm-unit-tests.yml",
            ".github/workflows/android-validation.yml",
            ".github/workflows/api37-device-diagnostics.yml",
            ".github/workflows/code-quality.yml",
            ".github/workflows/download-model-binaries.yml",
            ".github/workflows/repair-granite-model.yml",
            ".github/workflows/ffmpeg-abi.yml",
            ".github/workflows/granite-ttm-export.yml",
            ".github/workflows/sync-capability-registry.yml",
            ".github/workflows/refresh-sherpa-checksums.yml",
            ".github/workflows/localize-android-strings.yml",
            ".github/workflows/qa-apk.yml",
            ".github/workflows/release-aab.yml",
            ".github/workflows/manual-qa-apk.yml",
            ".github/workflows/android-lint.yml",
            ".github/workflows/moli-engine-ci.yml",
            ".github/workflows/moli-granite-ttm-onnx-export.yml",
            ".github/workflows/moli-release.yml",
            ".github/workflows/moli-security.yml",
            ".github/workflows/backend-functions.yml",
            ".github/workflows/deep-code-audit.yml",
            ".github/workflows/ffmpeg-native-build-9.0.2.yml",
            ".github/workflows/firebase-rules.yml",
            ".github/workflows/firebase-billing-symbol-audit.yml",
            ".github/workflows/firebase-deploy.yml",
            ".github/workflows/google-play-aab-production.yml",
            ".github/workflows/qa-apk-api-35.yml",
            ".github/workflows/qa-apk-api-36.yml",
            ".github/workflows/qa-apk-api-37-pixel-6.yml",
            ".github/workflows/qa-apk-package.yml",
            ".github/workflows/static-supply-chain.yml",
            ".github/workflows/directorx-engine-ci.yml",
            ".github/workflows/directorx-engine-security.yml",
            ".github/workflows/directorx-model-export.yml",
            ".github/workflows/gamma-end-to-end.yml",
            ".github/workflows/gamma-integration.yml",
        )

        private val REQUIRED_TRACKED = listOf(
            "README.md",
            "Licences/DirectorX/LICENSE",
            "docs/privacy-policy.md",
            "docs/play-data-safety.md",
            "app/build.gradle.kts",
            "app/src/main/AndroidManifest.xml",
            "gradle/libs.versions.toml",
        )
    }
}
