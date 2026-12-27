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
        self.assertIn('else if (code_ == "BEAT") mebibytes = 64;', native)
        self.assertIn('else if (code_ == "SCENE") mebibytes = 128;', native)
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

    def test_ai_plan_is_compiled_and_applied_through_editor_transaction(self):
        compiler = self.read("app/src/main/java/com/directorx/editor/ai/AiEditProjectDocumentCompiler.kt")
        view_model = self.read("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt")
        panel = self.read("app/src/main/java/com/directorx/editor/ui/editor/AutoEditPanel.kt")
        self.assertIn('baseDocument?.takeIf', compiler)
        self.assertIn('baseDocument = baseDocument', self.read("app/src/main/java/com/directorx/editor/nativeengine/MoliMediaOrchestrator.kt"))
        self.assertIn('applyAiEditDocument(compiled, request.baseProjectRevision)', view_model)
        self.assertIn('Create edit with AI', panel)
        self.assertIn('Import Granite GGUF model', panel)


if __name__ == "__main__":
    unittest.main()
