"""Release policy tests for model assets whose redistribution gates are open."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]


class ModelDistributionPolicyTests(unittest.TestCase):
    def read(self, relative: str) -> str:
        return (ROOT / relative).read_text(encoding="utf-8")

    def test_gradle_verification_refresh_tracks_curated_runtime_notice_registry(self):
        workflow = self.read(".github/workflows/refresh-gradle-verification.yml")
        self.assertIn("scripts/capability_registry.json", workflow)

    def test_optional_ai_model_downloads_require_explicit_opt_in(self):
        repository = self.read("app/src/main/java/com/directorx/editor/engine/SettingsRepository.kt")
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/settings/SettingsViewModel.kt")
        settings = self.read("app/src/main/java/com/directorx/editor/ui/settings/SettingsScreen.kt")
        ai_tools = self.read("app/src/main/java/com/directorx/editor/ui/editor/AiToolsDelegate.kt")
        self.assertIn("optionalAiModelDownloadsEnabled: Boolean = false", repository)
        self.assertIn("OPTIONAL_AI_MODEL_DOWNLOADS_ENABLED", repository)
        self.assertIn("setOptionalAiModelDownloadsEnabled", view_model)
        self.assertIn("optionalAiModelDownloadsEnabled", view_model)
        self.assertIn("settings_optional_ai_model_downloads", settings)
        self.assertIn("settings_optional_ai_downloads_disabled_hint", settings)
        self.assertIn("optionalModelDownloadWifiOnly()", ai_tools)

    def test_unapproved_granite_ttm_weights_are_not_packaged(self):
        gradle = self.read("app/build.gradle.kts")
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        license_review = self.read("Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md")
        self.assertNotIn('from(rootProject.file("MADAM/models/GraniteTTM"))', gradle)
        self.assertNotIn('"GraniteTTM/model.onnx"', gradle)
        self.assertNotIn('"GraniteTTM/model.onnx"', installer)
        self.assertIn("review required", license_review.lower())

    def test_only_integrated_models_are_explicitly_packaged(self):
        gradle = self.read("app/build.gradle.kts")
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        integrated = (
            ('include("EfficientDetLite0/efficientdet_lite0_int8.tflite", "PoseLandmarkerLite/pose_landmarker_lite.task")', "EfficientDetLite0/efficientdet_lite0_int8.tflite"),
            ('include("SileroVAD/model.onnx", "YAMNet/lite-model_yamnet_tflite_1.tflite", "YAMNet/yamnet_class_map.csv")', "SileroVAD/model.onnx"),
            ('include("SileroVAD/model.onnx", "YAMNet/lite-model_yamnet_tflite_1.tflite", "YAMNet/yamnet_class_map.csv")', "YAMNet/lite-model_yamnet_tflite_1.tflite"),
            ('include("EfficientDetLite0/efficientdet_lite0_int8.tflite", "PoseLandmarkerLite/pose_landmarker_lite.task")', "PoseLandmarkerLite/pose_landmarker_lite.task"),
            ('include("WhisperTinyMultilingual/encoder_model.onnx", "WhisperTinyMultilingual/decoder_model.onnx", "WhisperTinyMultilingual/tokenizer.json")', "WhisperTinyMultilingual/encoder_model.onnx"),
            ('include("WhisperTinyMultilingual/encoder_model.onnx", "WhisperTinyMultilingual/decoder_model.onnx", "WhisperTinyMultilingual/tokenizer.json")', "WhisperTinyMultilingual/decoder_model.onnx"),
            ('include("WhisperTinyMultilingual/encoder_model.onnx", "WhisperTinyMultilingual/decoder_model.onnx", "WhisperTinyMultilingual/tokenizer.json")', "WhisperTinyMultilingual/tokenizer.json"),
        )
        for gradle_path, installer_path in integrated:
            self.assertIn(gradle_path, gradle)
            self.assertIn(installer_path, installer)
        gated = (
            "Vision/SigLIP2W8A16",
            "Language/Granite3.3-2B-Instruct",
        )
        for model_path in gated:
            self.assertNotIn(model_path, gradle)
            self.assertNotIn(model_path, installer)

    def test_code_quality_fetches_only_model_payloads_required_by_android(self):
        workflow = self.read(".github/workflows/code-quality.yml")
        self.assertEqual(workflow.count("lfs: false"), 4)
        self.assertEqual(workflow.count("Fetch only Android-packaged model payloads"), 2)
        android_job = workflow.split("  android:", 1)[1].split("  instrumentation:", 1)[0]
        instrumentation_job = workflow.split("  instrumentation:", 1)[1]
        self.assertEqual(android_job.count("Fetch only Android-packaged model payloads"), 1)
        self.assertEqual(instrumentation_job.count("Fetch only Android-packaged model payloads"), 1)
        self.assertNotIn("lfs: true", workflow)
        self.assertIn('Models/Speech/WhisperTinyMultilingual/encoder_model.onnx,Models/Speech/WhisperTinyMultilingual/decoder_model.onnx', workflow)
        self.assertIn("Models/Segmentation/Sam21HieraTiny/**", workflow)
        self.assertIn("Models/Segmentation/SelfieSegmenter/**", workflow)
        self.assertIn("Models/Audio/SileroVAD/model.onnx", workflow)
        self.assertIn("Models/Audio/YAMNet/lite-model_yamnet_tflite_1.tflite", workflow)
        self.assertIn("Models/Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite", workflow)
        self.assertIn("Models/Vision/PoseLandmarkerLite/pose_landmarker_lite.task", workflow)
        self.assertNotIn("Granite3.3-2B-Instruct", workflow)
        self.assertNotIn("SigLIP2W8A16", workflow)
        self.assertIn("- name: Execute Android quality gates", workflow)
        self.assertIn(":app:testQaUnitTest :app:compileQaKotlin :siglip2runtime:compileQaKotlin :siglip2runtime:lintAnalyzeQa :app:verifyResolvedAdvisoryFloors :app:lintQa", workflow)
        self.assertIn("- name: Publish diagnostic reports", workflow)
        self.assertIn("- name: Run QA instrumentation suite on Android 15", workflow)

    def test_manual_release_workflows_fetch_only_base_aab_lfs_payloads_and_alias_api_37(self):
        required_lfs_payloads = (
            "Models/Audio/SileroVAD/model.onnx",
            "Models/Audio/YAMNet/lite-model_yamnet_tflite_1.tflite",
            "Models/Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite",
            "Models/Vision/PoseLandmarkerLite/pose_landmarker_lite.task",
            "Models/Speech/WhisperTinyMultilingual/encoder_model.onnx",
            "Models/Speech/WhisperTinyMultilingual/decoder_model.onnx",
            "Models/Speech/SherpaTts/Kokoro/model.onnx",
            "Models/Speech/SherpaTts/Kokoro/voices.bin",
            "Models/Speech/SherpaTts/Kokoro/tokens.txt",
            "Models/Speech/SherpaTts/Piper/model.onnx",
            "Models/Speech/SherpaTts/Piper/tokens.txt",
            "Models/Speech/SherpaTts/lexicon-en-us.txt",
            "Models/Segmentation/Sam21HieraTiny/**",
            "Models/Segmentation/SelfieSegmenter/**",
        )
        for relative in (
            ".github/workflows/release-aab.yml",
            ".github/workflows/firebase-billing-symbol-audit.yml",
        ):
            workflow = self.read(relative)
            self.assertIn("lfs: false", workflow)
            self.assertIn("git lfs pull --include=", workflow)
            self.assertIn("      DIRECTORX_FIREBASE_FUNCTIONS_REGION: ${{ secrets.DIRECTORX_FIREBASE_FUNCTIONS_REGION }}", workflow)
            self.assertNotIn("lfs: true", workflow)
            self.assertIn('ln -sfn android-37.0 "$ANDROID_SDK_ROOT/platforms/android-37"', workflow)
            self.assertIn('test -s "$ANDROID_SDK_ROOT/platforms/android-37/android.jar"', workflow)
            for payload in required_lfs_payloads:
                self.assertIn(payload, workflow, f"{relative} must fetch packaged payload {payload}")
            for optional in ("Models/Inpainting/LamaDilated", "Models/Vision/SigLIP2W8A16", "Models/Language/Granite3.3-2B-Instruct"):
                self.assertNotIn(optional, workflow)

    def test_manual_qa_apk_fetches_only_base_aab_lfs_payloads(self):
        workflow = self.read(".github/workflows/qa-apk.yml")
        required_lfs_payloads = (
            "Models/Audio/SileroVAD/model.onnx",
            "Models/Audio/YAMNet/lite-model_yamnet_tflite_1.tflite",
            "Models/Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite",
            "Models/Vision/PoseLandmarkerLite/pose_landmarker_lite.task",
            "Models/Speech/WhisperTinyMultilingual/encoder_model.onnx",
            "Models/Speech/WhisperTinyMultilingual/decoder_model.onnx",
            "Models/Speech/SherpaTts/Kokoro/model.onnx",
            "Models/Speech/SherpaTts/Kokoro/voices.bin",
            "Models/Speech/SherpaTts/Kokoro/tokens.txt",
            "Models/Speech/SherpaTts/Piper/model.onnx",
            "Models/Speech/SherpaTts/Piper/tokens.txt",
            "Models/Speech/SherpaTts/lexicon-en-us.txt",
            "Models/Segmentation/Sam21HieraTiny/**",
            "Models/Segmentation/SelfieSegmenter/**",
        )
        self.assertIn("lfs: false", workflow)
        self.assertIn("git lfs pull --include=", workflow)
        self.assertNotIn("lfs: true", workflow)
        self.assertIn('ln -sfn android-37.0 "$ANDROID_SDK_ROOT/platforms/android-37"', workflow)
        for payload in required_lfs_payloads:
            self.assertIn(payload, workflow, f"QA APK workflow must fetch packaged payload {payload}")
        for optional in ("Models/Inpainting/LamaDilated", "Models/Vision/SigLIP2W8A16", "Models/Language/Granite3.3-2B-Instruct"):
            self.assertNotIn(optional, workflow)

    def test_backend_job_checks_locked_dependencies_and_typescript_tests(self):
        workflow = self.read(".github/workflows/code-quality.yml")
        backend_job = workflow.split("  backend:", 1)[1].split("  android:", 1)[0]
        self.assertIn("working-directory: backend/functions", backend_job)
        self.assertIn("npm ci --no-audit --no-fund", backend_job)
        self.assertIn("run: npm test", backend_job)
        self.assertNotIn("Fetch only Android-packaged model payloads", backend_job)

    def test_multilingual_whisper_tokenizer_is_fetched_and_verified_for_offline_bundle(self):
        gradle = self.read("app/build.gradle.kts")
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        expected_sha = "27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566"
        self.assertIn("WhisperTinyMultilingual/tokenizer.json", gradle)
        self.assertIn("WhisperTinyMultilingual/tokenizer.json", installer)
        self.assertIn(expected_sha, gradle)
        self.assertIn(expected_sha, installer)
        self.assertIn("tokenizerExpectedBytes = 2_480_466L", gradle)
        self.assertIn("output.fd.sync()", gradle)

    def test_bundled_model_fast_path_uses_metadata_and_install_repairs_verify_digests(self):
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        self.assertIn("The marker records each immutable payload's size and modification time", installer)
        self.assertIn("file.lastModified()", installer)
        self.assertIn("file.length()", installer)
        self.assertIn("val fingerprint = markerFingerprint(root)", installer)
        self.assertIn("(payload.sha256 == null || sha256(target) == payload.sha256)", installer)
        self.assertIn("if (installMarker.exists()) installMarker.delete()", installer)
        self.assertNotIn("payloads.all { payload ->", installer)

    def test_bundled_model_replacement_is_synced_and_rollback_safe(self):
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        self.assertIn("fileOutput.fd.sync()", installer)
        self.assertIn("markerOutput.fd.sync()", installer)
        self.assertIn("val stagedLength = staged.length()", installer)
        self.assertIn("val backup = File(target.parentFile ?: root, \"${target.name}.previous\")", installer)
        self.assertIn("if (hadTarget && backup.exists()) backup.renameTo(target)", installer)
        self.assertIn("target.length() == stagedLength", installer)

    def test_bundled_model_install_propagates_cancellation(self):
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        self.assertIn("import kotlinx.coroutines.CancellationException", installer)
        self.assertIn("coroutineContext.ensureActive()", installer)
        self.assertIn("while (true)", installer)
        self.assertIn("catch (cancelled: CancellationException)", installer)
        self.assertIn("throw cancelled", installer)

    def test_interrupted_model_publication_recovers_verified_previous_copy(self):
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        self.assertIn("Recover the previous complete model", installer)
        self.assertIn("val backupVerified", installer)
        self.assertIn("val targetVerified", installer)
        self.assertIn("if (!targetVerified && backupVerified)", installer)
        self.assertIn("Cannot recover previous model copy", installer)

    def test_granite_ttm_adapter_is_explicit_owner_import_not_bundle(self):
        adapter = self.read("MADAM/platform/android/src/main/java/com/directorx/editor/engine/GraniteTtmForecaster.kt")
        self.assertIn("owner-imported", adapter)
        self.assertIn("not bundled in the APK/AAB", adapter)


    def test_base_aab_remains_exactly_the_verified_17_payloads(self):
        gradle = self.read("app/build.gradle.kts")
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        required = gradle.split("val requiredAssets = listOf(", 1)[1].split(")", 1)[0]
        self.assertEqual(required.count('"'), 34, "Base AAB manifest must remain exactly 17 payload paths")
        for payload in (
            "SileroVAD/model.onnx",
            "YAMNet/lite-model_yamnet_tflite_1.tflite",
            "YAMNet/yamnet_class_map.csv",
            "EfficientDetLite0/efficientdet_lite0_int8.tflite",
            "PoseLandmarkerLite/pose_landmarker_lite.task",
            "WhisperTinyMultilingual/encoder_model.onnx",
            "WhisperTinyMultilingual/decoder_model.onnx",
            "WhisperTinyMultilingual/tokenizer.json",
            "SelfieSegmenter/SelfieSegmenter.tflite",
            "Sam21HieraTiny/Sam2Encoder.onnx",
            "Sam21HieraTiny/Sam2Decoder.onnx",
            "SherpaTts/Kokoro/model.onnx",
            "SherpaTts/Kokoro/voices.bin",
            "SherpaTts/Kokoro/tokens.txt",
            "SherpaTts/Piper/model.onnx",
            "SherpaTts/Piper/tokens.txt",
            "SherpaTts/lexicon-en-us.txt",
        ):
            self.assertIn(payload, required)
            self.assertIn(payload, installer)

    def test_all_non_base_catalogue_models_are_separate_optional_packages(self):
        gradle = self.read("app/build.gradle.kts")
        installer = self.read("app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt")
        matrix = self.read("docs/MODEL_BUNDLE_AND_DELIVERY_MATRIX.md")
        for optional_path in (
            "Models/Inpainting/LamaDilated",
            "Models/StyleTransfer/Udnie",
            "Models/Interpolation/Rife49",
            "Models/Upscaling/RealEsrganX4Plus",
            "Models/Matting/ModNet",
            "Models/Speech/WhisperTinyEn",
            "Models/Language/Granite3.3-2B-Instruct",
            "Models/Vision/SigLIP2W8A16",
        ):
            self.assertNotIn(optional_path, gradle)
            self.assertNotIn(optional_path, installer)
            self.assertIn(optional_path, matrix)
        self.assertIn("MADAM/models/GraniteTTM", matrix)
        self.assertIn("blocked", matrix.lower())

    def test_settings_optional_model_manager_calls_real_engine_verifiers(self):
        settings = self.read("app/src/main/java/com/directorx/editor/ui/settings/SettingsViewModel.kt")
        engines = {
            "lama": ("app/src/main/java/com/directorx/editor/engine/InpaintingEngine.kt", "suspend fun verifyModel()"),
            "udnie": ("app/src/main/java/com/directorx/editor/engine/StyleTransferEngine.kt", "suspend fun verifyStyleModel()"),
            "rife": ("app/src/main/java/com/directorx/editor/engine/FrameInterpolationEngine.kt", "suspend fun verifyModel()"),
            "upscale": ("app/src/main/java/com/directorx/editor/engine/UpscaleEngine.kt", "suspend fun verifyModel()"),
            "modnet": ("app/src/main/java/com/directorx/editor/engine/VideoMattingEngine.kt", "suspend fun verifyModel()"),
        }
        for model_id, (path, verifier) in engines.items():
            source = self.read(path)
            self.assertIn(verifier, source, f"{model_id} must expose checksum verification to Settings")
            self.assertIn(f'"{model_id}"', settings)
        self.assertIn("fun cancelOptionalModelDownload", settings)
        self.assertIn("fun removeOptionalModel", settings)


    def test_large_granite_models_are_connected_as_explicit_imports_only(self):
        settings = self.read("app/src/main/java/com/directorx/editor/ui/settings/SettingsScreen.kt")
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/settings/SettingsViewModel.kt")
        granite = self.read("app/src/main/java/com/directorx/editor/ai/GraniteEditModel.kt")
        ttm = self.read("MADAM/platform/android/src/main/java/com/directorx/editor/engine/GraniteTtmForecaster.kt")
        self.assertIn("graniteModelPicker.launch", settings)
        self.assertIn("viewModel::importGraniteEditModel", settings)
        self.assertIn("fun importGraniteEditModel(uri: Uri)", view_model)
        self.assertIn("fun removeGraniteEditModel()", view_model)
        self.assertIn("EXPECTED_SHA256", granite)
        self.assertIn("suspend fun removeModel()", granite)
        self.assertIn("graniteTtmManifestPicker.launch", settings)
        self.assertIn("fun importGraniteTtmModel(modelUri: Uri, manifestUri: Uri)", view_model)
        self.assertIn("fun removeGraniteTtmModel()", view_model)
        self.assertIn("suspend fun removeModel()", ttm)
        self.assertIn("owner-imported", ttm)
        self.assertIn("bundled multilingual Whisper model", settings)

    def test_lama_source_record_matches_apache_model_license_and_optional_delivery(self):
        source = self.read("Models/Inpainting/LamaDilated/Source.txt")
        self.assertIn("Apache-2.0", source)
        self.assertIn("optional separate package", source)
        self.assertNotIn("metadata is 'other'", source)


    def test_release_supply_chain_gate_covers_the_optional_feature_runtime(self):
        gradle = self.read("app/build.gradle.kts")
        self.assertIn('"siglip2runtime:releaseRuntimeClasspath"', gradle)
        self.assertIn("resolved.groupBy", gradle)
        self.assertIn("multiple versions across app/feature runtime graphs", gradle)
        self.assertIn('"com.qualcomm.qti:onnxruntime-android-qnn" to "2.7.0"', gradle)
        self.assertIn('"com.qualcomm.qti:qnn-runtime" to "2.51.0"', gradle)
        self.assertIn('"com.microsoft.onnxruntime:onnxruntime-android" to "1.28.0"', gradle)
        self.assertIn('"androidx.annotation:annotation" to "1.10.0"', gradle)

    def test_release_aab_artifacts_include_optional_feature_symbols_and_mapping(self):
        workflow = self.read(".github/workflows/release-aab.yml")
        self.assertIn("siglip2runtime/build/outputs/native-debug-symbols/release/", workflow)
        self.assertIn("siglip2runtime/build/outputs/mapping/release/", workflow)
        self.assertNotIn(r"app/build/outputs/native-debug-symbols/release/\n", workflow)

    def test_siglip2_runtime_inspection_checks_out_the_intake_commit(self):
        workflow = self.read(".github/workflows/inspect-siglip2-qnn-runtime.yml")
        self.assertIn("github.event.workflow_run.head_sha || github.sha", workflow)
        self.assertIn("siglip2-qualcomm-source-manifest-${{ github.event.workflow_run.id || inputs.source_run_id }}", workflow)

    def test_emulator_shards_run_even_when_release_aab_smoke_fails(self):
        workflow = self.read(".github/workflows/code-quality.yml")
        self.assertIn("if: ${{ !cancelled() && needs.android.result != 'cancelled' }}", workflow)
        self.assertIn("shard: [0, 1, 2]", workflow)

    def test_dynamic_feature_delivery_title_is_defined_in_base_resource_table(self):
        feature_manifest = self.read("siglip2runtime/src/main/AndroidManifest.xml")
        base_strings = self.read("app/src/main/res/values/strings.xml")
        title = re.search(r'dist:title="@string/([^"]+)"', feature_manifest)
        self.assertIsNotNone(title, "On-demand feature must declare a dist:title resource")
        self.assertRegex(
            base_strings,
            rf'<string name="{re.escape(title.group(1))}">[^<]+</string>',
        )
        feature_strings = ROOT / "siglip2runtime/src/main/res/values/strings.xml"
        self.assertFalse(
            feature_strings.exists(),
            "The delivery title belongs to the base resource table, not only the feature split",
        )

if __name__ == "__main__":
    unittest.main()
