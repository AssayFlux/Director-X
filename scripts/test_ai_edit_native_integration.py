"""Static integration contracts for the native Granite edit worker."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]


class AiEditNativeIntegrationTests(unittest.TestCase):
    def read(self, relative: str) -> str:
        return (ROOT / relative).read_text(encoding="utf-8")

    def test_granite_worker_is_registered_and_memory_admitted(self):
        native = self.read("app/src/main/cpp/jni/moli_bridge.cpp")
        self.assertIn('"GRANITE_EDIT"})', native)
        self.assertIn('else if (code_ == "GRANITE_EDIT") mebibytes = 2200;', native)
        self.assertIn('else if (code_ == "BEAT") mebibytes = 256;', native)
        self.assertIn('else if (code_ == "SCENE") mebibytes = 256;', native)
        catalog = self.read("engine/core/include/moli/engine/workers.hpp")
        self.assertIn('{"BEAT", "Spectral-flux beat and onset analysis"', catalog)
        self.assertIn('{"SCENE", "Bounded scene-change sampling"', catalog)
        self.assertIn('"BEAT", "SCENE", "GRANITE_EDIT"', native)
        self.assertIn('code == "CHROMA" || code == "DENOISE" || code == "BEAT" || code == "SCENE" || code == "GRANITE_EDIT";', native)
        self.assertIn('{"additionalProperties", false}', native)

    def test_native_host_dispatches_to_checksum_verified_granite_model(self):
        host = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliPhaseTwoWorkerHost.kt")
        orchestrator = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt")
        model = self.read("app/src/main/java/com/directorx/editor/ai/GraniteEditModel.kt")
        self.assertIn('graniteEditModel.generateJson(prompt, maxTokens)', host)
        self.assertIn('check(isWorkerAvailable("GRANITE_EDIT"))', orchestrator)
        self.assertIn('"raw_plan"', host)
        self.assertIn('hash == EXPECTED_SHA256', model)
        self.assertIn('EXPECTED_SHA256 = "ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852"', model)
        self.assertNotIn('EXPECTED_BYTES && hash', model)
        self.assertIn('suspend fun isInstalled(): Boolean = lock.withLock', model)
        phase_two_host = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliPhaseTwoWorkerHost.kt")
        orchestrator = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt")
        self.assertIn('suspend fun isGraniteEditModelInstalled()', phase_two_host)
        self.assertIn('suspend fun isGraniteEditModelInstalled()', orchestrator)
        staged_pointer = self.read('Models/Language/Granite3.3-2B-Instruct/granite-3.3-2b-instruct-Q4_K_M.gguf')
        self.assertIn('oid sha256:787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10', staged_pointer)
        self.assertNotIn('oid sha256:ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852', staged_pointer)

    def test_granite_native_generation_is_json_grammar_constrained(self):
        bridge = self.read("app/src/main/cpp/jni/granite_bridge.cpp")
        self.assertIn("llama_sampler_init_grammar", bridge)
        self.assertIn("kGraniteJsonObjectGrammar", bridge)
        self.assertIn("llama_sampler_chain_add(sampler, json_grammar)", bridge)
        self.assertIn("llama_sampler_chain_add(sampler, llama_sampler_init_greedy())", bridge)

    def test_granite_bridge_uses_non_deprecated_llama_batch_api(self):
        bridge = self.read("app/src/main/cpp/jni/granite_bridge.cpp")
        self.assertIn("llama_batch_ext_init(g_context)", bridge)
        self.assertIn("llama_batch_ext_add_token", bridge)
        self.assertIn("llama_batch_ext_set_pos", bridge)
        self.assertIn("llama_batch_ext_set_output_logits", bridge)
        self.assertIn("llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, batch)", bridge)
        self.assertIn("llama_batch_ext_free(batch)", bridge)
        self.assertNotIn("llama_decode(", bridge)
        self.assertNotIn("llama_batch_init(", bridge)
        self.assertNotIn("llama_batch_free(", bridge)

    def test_scene_and_beat_workers_reach_admitted_android_adapters(self):
        orchestrator = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt")
        host = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliPhaseTwoWorkerHost.kt")
        native = self.read("app/src/main/cpp/jni/moli_bridge.cpp")
        self.assertIn('"TRACK", "FLOW", "UPSCALE", "GRANITE_EDIT", "SCENE", "BEAT"', orchestrator)
        self.assertIn('sampleSceneChanges(retriever, durationMs)', orchestrator)
        self.assertIn('item.put("sceneAnalysis", scene)', orchestrator)
        self.assertIn('getScaledFrameAtTime', orchestrator)
        self.assertIn('beatDetectionEngine.detectBeats(uri, onProgress)', orchestrator)
        self.assertIn('capability("SCENE", true', host)
        self.assertIn('capability("BEAT", true', host)
        self.assertIn('else if (code_ == "BEAT") mebibytes = 256;', native)
        self.assertIn('else if (code_ == "SCENE") mebibytes = 256;', native)

    def test_manual_and_ai_edit_preview_lifecycle_is_cancellable_and_bounded(self):
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt")
        validator = self.read("app/src/main/java/com/directorx/editor/ai/AiEditPreviewValidator.kt")
        preview = self.read("app/src/main/java/com/directorx/editor/engine/VideoEngine.kt")
        native_bridge = self.read("app/src/main/java/com/directorx/editor/nativeengine/NativeMediaBridge.kt")
        validator_test = self.read("app/src/test/java/com/directorx/editor/ai/AiEditPreviewValidatorTest.kt")

        self.assertIn("ensureActive()", view_model)
        self.assertIn("rebuildPlayerTimelineAndAwait()", view_model)
        self.assertIn("saveProjectAndAwait()", view_model)
        self.assertIn("aiEditPreviewReady = applied && previewReady", view_model)
        self.assertIn("validateLocalMediaCancellable", validator)
        self.assertIn("getScaledFrameAtTime", validator)
        self.assertIn("catch (cancelled: kotlinx.coroutines.CancellationException)", validator)
        self.assertIn("checkActive()", validator)
        self.assertIn("previewCompositionBuildMutex.lock()", preview)
        self.assertIn("previewCompositionBuildMutex.unlock()", preview)
        self.assertIn("completion.await()", native_bridge)
        self.assertIn("withContext(NonCancellable)", native_bridge)
        self.assertIn("nativeCancelJob(jobId)", native_bridge)
        self.assertIn("nativeReleaseJob(jobId)", native_bridge)
        self.assertIn("cancellationDuringFrameSamplingIsNotConverted", validator_test)
        self.assertIn("cancellationDuringAudioDecodeIsNotConverted", validator_test)

    def test_interrupted_autosave_and_worker_resources_are_recoverable(self):
        autosave = self.read("app/src/main/java/com/directorx/editor/engine/ProjectAutoSave.kt")
        recovery_test = self.read("app/src/test/java/com/directorx/editor/engine/ProjectAutoSaveReadOnlyRecoveryTest.kt")
        gc_test = self.read("app/src/test/java/com/directorx/editor/engine/ManagedMediaGcTest.kt")
        pixel = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliPhaseOneWorkerHost.kt")
        denoise = self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliPhaseThreeWorkerHost.kt")

        self.assertIn("val interruptedTemp = getTempFile(projectId)", autosave)
        self.assertIn("suspend fun commitDocument(", autosave)
        self.assertIn("getCommitJournalFile(projectId)", autosave)
        self.assertIn("latestPersistedDocument(projectId)", autosave)
        self.assertIn("Skipped stale autosave snapshot", autosave)
        self.assertIn("request.takeIf { wroteSnapshot }", autosave)
        self.assertIn("Recovering an interrupted project commit", autosave)
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt")
        self.assertIn("succeeded && request == null", view_model)
        self.assertIn("lastIssuedProjectSaveTimestamp", view_model)
        self.assertIn("val project = projectForSave(snapshot)", view_model)
        self.assertIn("getTempFile(projectId).exists()", autosave)
        self.assertIn('f.name.endsWith(".tmp")', autosave)
        self.assertNotIn('endsWith(".tmp") }?.forEach { it.delete() }', autosave)
        self.assertIn("completeInterruptedTempIsRecoveredBeforeOlderPrimary", recovery_test)
        self.assertIn("tempOnlyRecoveryIsDiscoverableAndReadWithoutPromotion", recovery_test)
        self.assertIn("pendingRoomCommitJournalRecoversCompleteDocumentAfterDatabaseFailure", recovery_test)
        self.assertIn("newerPeriodicAutosaveWinsOverAnOlderPendingCommitJournal", recovery_test)
        self.assertIn("delayedOlderAutosaveCannotReplaceNewerCommittedRevision", recovery_test)
        coordinator_test = self.read("app/src/test/java/com/directorx/editor/engine/ProjectPersistenceCoordinatorTest.kt")
        self.assertIn("transactionalWriterCanPersistTheJournalSelectedCanonicalRevision", coordinator_test)
        self.assertIn('proj-interrupted.tmp', gc_test)
        self.assertIn('file:///media/journal.mp4', gc_test)
        self.assertIn("cropped.recycle()", pixel)
        self.assertIn("fileStream.fd.sync()", pixel)
        self.assertIn("val result = Bitmap.createBitmap(outputPixels, width, height", denoise)
        self.assertIn("finally {\n                result.recycle()", denoise)

    def test_ai_plan_is_compiled_and_applied_through_editor_transaction(self):
        compiler = self.read("app/src/main/java/com/directorx/editor/ai/AiEditProjectDocumentCompiler.kt")
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt")
        panel = self.read("app/src/main/java/com/directorx/editor/ui/editor/AutoEditPanel.kt")
        self.assertIn('baseDocument?.takeIf', compiler)
        self.assertIn('baseDocument = baseDocument', self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt"))
        self.assertIn('applyAiEditDocument(compiled, request.baseProjectRevision)', view_model)
        decoder = self.read("app/src/main/java/com/directorx/editor/ai/GraniteEditPlanDecoder.kt")
        self.assertIn('decode(rawPlan, request, analysis)', self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt"))
        self.assertIn('validateCaptionGrounding(plan.operations, analysis)', decoder)
        self.assertIn('stringResource(R.string.ai_edit_create)', panel)
        self.assertIn('stringResource(R.string.ai_edit_import_model)', panel)
        utility_host = self.read("app/src/main/java/com/directorx/editor/ui/editor/EditorUtilityPanelHost.kt")
        self.assertIn("LaunchedEffect(state.panels.isOpen(PanelId.AUTO_EDIT))", utility_host)
        self.assertIn("viewModel.refreshGraniteEditModelStatus()", utility_host)


if __name__ == "__main__":
    unittest.main()
