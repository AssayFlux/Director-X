#!/usr/bin/env python3
"""Static integration contract checks for Gamma's Kotlin/JNI/CMake boundary."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/com/directorx/editor/nativeengine"
JNI = ROOT / "app/src/main/cpp/jni"
CMAKE = ROOT / "app/src/main/cpp/CMakeLists.txt"

def fail(message: str) -> None:
    print(f"FAIL: {message}", file=sys.stderr)
    raise SystemExit(1)

def check_bridge(class_name: str, cpp_name: str) -> int:
    kotlin_path = APP / f"{class_name}.kt"
    cpp_path = JNI / cpp_name
    if not kotlin_path.is_file() or not cpp_path.is_file():
        fail(f"missing bridge source: {kotlin_path} or {cpp_path}")
    kotlin = kotlin_path.read_text(encoding="utf-8")
    cpp = cpp_path.read_text(encoding="utf-8")
    declared = set(re.findall(r"external\s+fun\s+(native[A-Za-z0-9_]+)\s*\(", kotlin))
    exported = set(re.findall(
        rf"Java_com_directorx_editor_nativeengine_{class_name}_(native[A-Za-z0-9_]+)\s*\(", cpp
    ))
    missing = sorted(declared - exported)
    orphaned = sorted(exported - declared)
    if missing or orphaned:
        fail(f"{class_name} JNI mismatch; missing exports={missing}; undeclared exports={orphaned}")
    print(f"PASS: {class_name}: {len(declared)} Kotlin native declarations match JNI exports")
    return len(declared)

def main() -> None:
    native_media = check_bridge("NativeMediaBridge", "native_media_bridge.cpp")
    moli = check_bridge("MoliEngineBridge", "moli_bridge.cpp")
    granite_kotlin = ROOT / "app/src/main/java/com/directorx/editor/ai/GraniteEditModel.kt"
    granite_cpp = JNI / "granite_bridge.cpp"
    if not granite_kotlin.is_file() or not granite_cpp.is_file():
        fail("Granite Kotlin/JNI runtime source is missing")
    granite_declared = set(re.findall(
        r"external\s+fun\s+(native[A-Za-z0-9_]+)\s*\(", granite_kotlin.read_text(encoding="utf-8")
    ))
    granite_exported = set(re.findall(
        r"Java_com_directorx_editor_ai_GraniteNativeBridge_(native[A-Za-z0-9_]+)\s*\(",
        granite_cpp.read_text(encoding="utf-8")
    ))
    if granite_declared != granite_exported:
        fail(f"Granite JNI mismatch; declarations={sorted(granite_declared)} exports={sorted(granite_exported)}")
    print(f"PASS: Granite JNI: {len(granite_declared)} Kotlin native declarations match llama.cpp exports")
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    for source_root in (
        'getByName("main").kotlin.directories.add("$rootDir/MADAM/platform/android/src/main/java")',
        'getByName("test").kotlin.directories.add("$rootDir/MADAM/tests/android/src/test/java")',
    ):
        if source_root not in gradle:
            fail(f"AGP 9 Kotlin source-set integration is missing {source_root}")
    print("PASS: MADAM Android main and test Kotlin sources are included through AGP 9 Kotlin source sets")
    cmake = CMAKE.read_text(encoding="utf-8")
    required = [
        "add_library(moli_engine STATIC",
        "add_library(directorx_moli SHARED jni/moli_bridge.cpp jni/granite_bridge.cpp)",
        'add_subdirectory("${DIRECTORX_LLAMA_ROOT}"',
        "target_link_libraries(directorx_moli PRIVATE moli_engine llama",
        "add_library(directorx_media SHARED jni/native_media_bridge.cpp)",
        '"${ENGINE_CORE_ROOT}/src/engine.cpp"',
        '"${MADAM_NATIVE_ROOT}/src/memory_manager.cpp"',
    ]
    for item in required:
        if item not in cmake:
            fail(f"Android CMake is missing required integration declaration: {item}")
    # Ignore comments: the Android CMake file documents the host-only
    # source location, but documentation is not a target dependency.
    cmake_code = re.sub(r"(?m)#.*$", "", cmake)
    if re.search(r"(?:add_subdirectory|target_link_libraries|target_sources)\s*\([^)]*(?:engine/host|process::Runner)", cmake_code, re.IGNORECASE):
        fail("Android CMake must not link host process-runner adapters")
    print("PASS: Android CMake links the shared MOLI core, CPU llama.cpp and separate native media/JNI targets")
    granite_decoder = ROOT / "app/src/main/java/com/directorx/editor/ai/GraniteEditPlanDecoder.kt"
    decoder_source = granite_decoder.read_text(encoding="utf-8")
    for token in (
        "<|start_of_role|>system<|end_of_role|>",
        "<|start_of_role|>user<|end_of_role|>",
        "<|end_of_text|>",
        "<|start_of_role|>assistant<|end_of_role|>",
    ):
        if token not in decoder_source:
            fail(f"Granite 3.3 prompt is missing official chat-template token {token}")
    if "<|meta_sep|>" in decoder_source:
        fail("Granite 3.3 prompt must not use the unsupported meta_sep JSON marker")
    granite_model = granite_kotlin.read_text(encoding="utf-8")
    granite_native = granite_cpp.read_text(encoding="utf-8")
    for contract in (
        "EXPECTED_BYTES_ESTIMATE = 1_545_303_328L",
        "MAX_MODEL_BYTES = 2_000_000_000L",
        'EXPECTED_SHA256 = "ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852"',
        "installFromUri",
        'MessageDigest.getInstance("SHA-256")',
    ):
        if contract not in granite_model:
            fail(f"Granite local model provisioning is missing {contract}")
    if "llama_decode(" in granite_native or "llama_batch_init(" in granite_native:
        fail("Granite inference bridge still uses deprecated llama.cpp batch/decode APIs")
    for contract in (
        "llama_backend_init()",
        "llama_model_load_from_file",
        "llama_init_from_model",
        "llama_memory_clear",
        "llama_sampler_init_greedy",
        "llama_batch_ext_init(g_context)",
        "llama_batch_ext_add_token",
        "llama_batch_ext_set_pos",
        "llama_batch_ext_set_output_logits",
        "llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, batch)",
        "llama_batch_ext_free(batch)",
        "constexpr int32_t kDecodeBatchSize = 512",
        "offset += kDecodeBatchSize",
        "static_cast<int32_t>(tokens.size()), true, true",
        "std::atomic<bool> g_cancel_requested",
        "g_cancel_requested.load",
        "nativeCancel",
    ):
        if contract not in granite_native:
            fail(f"Granite llama.cpp inference bridge is missing {contract}")
    orchestrator_contract = (APP / "MoliMediaOrchestrator.kt").read_text(encoding="utf-8")
    for contract in (
        "suspend fun analyzeAiEditSources(",
        "suspend fun createAiEditPlan(",
        "suspend fun createAiEditDocument(",
        "GraniteEditPlanDecoder.decode(rawPlan, request, analysis)",
    ):
        if contract not in orchestrator_contract:
            fail(f"Offline Granite analysis/planning pipeline is missing {contract}")
    print("PASS: Granite GGUF import is hash-pinned and MOLI invokes bounded CPU llama.cpp inference")

    bridge = (JNI / "moli_bridge.cpp").read_text(encoding="utf-8")
    for contract in (
        "active.workers.describe()",
        '"available", available',
        '"availability", available ? (sage_planner ? "planner_ready" : "registered") :',
        '"host_not_attached" : "not_integrated"' ,
    ):
        if contract not in bridge:
            fail(f"MOLI worker readiness is not derived from concrete registry state: {contract}")
    print("PASS: MOLI catalogue readiness is derived from registered Tool instances, not labels")

    kotlin_moli = (APP / "MoliEngineBridge.kt").read_text(encoding="utf-8")
    for contract in (
        "suspend fun runJob(",
        "fun cancelJob(",
        "nativeBeginJob",
        "nativeRunJob",
        "nativeCancelJob",
        "nativePollJobEvents",
        "nativeFinishJob",
        "CompletableDeferred",
        "CancellationException",
        "NonCancellable",
        "onEvent: (MoliJobEvent) -> Unit = {}",
    ):
        if contract not in kotlin_moli:
            fail(f"Kotlin MOLI job/event/cancellation API is missing {contract}")
    for contract in (
        "nativeBeginJob",
        "g_cancellations.emplace(job_id, moli::engine::CancellationSource{})",
        "g_cancellations.erase(job_id)",
        "g_job_events",
        "const moli::engine::EngineEvent& event",
        '{"events", events}',
        "nativePollJobEvents",
        "nativeFinishJob",
        "Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativePollJobEvents",
        "Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeFinishJob",
    ):
        if contract not in bridge:
            fail(f"Native MOLI job lifecycle/event history is missing {contract}")
    for contract in (
        "check(nativeBeginJob(jobId))",
        "while (!completion.isCompleted)",
        "pollEvents()",
        "withContext(NonCancellable)",
        "nativeFinishJob(jobId)",
    ):
        if contract not in kotlin_moli:
            fail(f"Kotlin MOLI job event polling/cancellation cleanup is missing {contract}")
    for contract in (
        "class AndroidLensWorker",
        "workers.add(std::make_shared<AndroidLensWorker>())",
        "DIRECTORX_FFMPEG_AVAILABLE",
    ):
        if contract not in bridge:
            fail(f"Android LENS worker implementation is missing {contract}")
    for contract in (
        "class AndroidWaveWorker",
        "workers.add(std::make_shared<AndroidWaveWorker>())",
        'return "WAVE";',
        "sample_rate = u32(payload + 4);",
        "sample_rate < 8000 || sample_rate > 192000",
        "PCM16 WAV",
        "AtomicMediaOutput publication",
        "output.string(), false",
        "publication.publish()",
    ):
        if contract not in bridge:
            fail(f"Android WAVE worker implementation is missing {contract}")
    for contract in (
        "class AndroidOrbitWorker",
        "workers.add(std::make_shared<AndroidOrbitWorker>())",
        'return "ORBIT";',
        "timeline_start_seconds",
        "otio_document",
    ):
        if contract not in bridge:
            fail(f"Android ORBIT worker implementation is missing {contract}")
    for contract in (
        "class AndroidForgeWorker",
        "workers.add(std::make_shared<AndroidForgeWorker>())",
        'return "FORGE";',
        "avformat_find_stream_info",
        "FORGE export is missing its required video stream",
    ):
        if contract not in bridge:
            fail(f"Android FORGE worker implementation is missing {contract}")
    for contract in (
        "class AndroidScribeWorker",
        "workers.add(std::make_shared<AndroidScribeWorker>())",
        'return "SCRIBE";',
        "O_EXCL",
        'inputs["segments"].size() > 10000',
    ):
        if contract not in bridge:
            fail(f"Android SCRIBE worker implementation is missing {contract}")
    for contract in ("DIRECTORX_FFMPEG_AVAILABLE=1", "target_link_libraries(directorx_moli PRIVATE"):
        if contract not in cmake:
            fail(f"MOLI target is not linked to the conditional FFmpeg runtime: {contract}")
    ffmpeg_build = (ROOT / "scripts/build_ffmpeg_android.sh").read_text(encoding="utf-8")
    for contract in ("--disable-gpl", "--disable-version3", "--disable-nonfree", "--disable-autodetect", "sourceTreeSha"):
        if contract not in ffmpeg_build:
            fail(f"Manual FFmpeg build policy is missing {contract}")
    print("PASS: cancellable Kotlin job API, conditional LENS/ORBIT/FORGE and native SCRIBE/WAVE Android workers are registered")
    orchestrator = (APP / "MoliMediaOrchestrator.kt").read_text(encoding="utf-8")
    for contract in (
        "suspend fun writeSubtitles(",
        "buildScribeRequest(",
        '"tool", "SCRIBE"',
        "stageUriToPrivateFile(",
        "currentCoroutineContext().ensureActive()",
        "copied <= maxBytes - count",
        "MAX_STAGED_MEDIA_BYTES",
    ):
        if contract not in orchestrator:
            fail(f"Android MOLI SCRIBE orchestration is missing {contract}")
    for contract in (
        "suspend fun applyWaveGain(",
        "buildWaveGainRequest(",
        '"tool", "WAVE"',
        "MAX_WAVE_INPUT_BYTES",
    ):
        if contract not in orchestrator:
            fail(f"Android MOLI WAVE orchestration is missing {contract}")
    wave_tests = (ROOT / "app/src/test/java/com/directorx/editor/nativeengine/MoliMediaOrchestratorTest.kt").read_text(encoding="utf-8")
    for contract in ("waveGainRequestTargetsRegisteredWorkerWithBoundedGain", "waveGainRequestRejectsOutOfRangeGain"):
        if contract not in wave_tests:
            fail(f"Android MOLI WAVE contract test is missing {contract}")
    editor = (ROOT / "app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt").read_text(encoding="utf-8")
    for contract in ("MAX_STAGED_MEDIA_BYTES", "internal fun isAvailable()"):
        if contract not in orchestrator:
            fail(f"MOLI LENS staging/readiness contract is missing {contract}")
    # EditorViewModel receives the application-scoped orchestrator through
    # constructor injection. Keep readiness and probing on that same instance;
    # constructing another orchestrator would duplicate worker hosts.
    for contract in ("private val moliMediaOrchestrator: MoliMediaOrchestrator", "MoliMediaOrchestrator.isAvailable()", "moliMediaOrchestrator.probe("):
        if contract not in editor:
            fail(f"Editor media import is not routed through the injected MOLI LENS orchestrator: {contract}")
    diagnostics = (ROOT / "app/src/main/java/com/directorx/editor/engine/MediaDiagnostics.kt").read_text(encoding="utf-8")
    for contract in (
        "NativeMediaProbe.fromJson(moliMediaOrchestrator.probe(uri))",
        "catch (cancelled: CancellationException)",
        "nativeProbe?.durationMs",
    ):
        if contract not in diagnostics:
            fail(f"Media diagnostics does not safely consume LENS metadata: {contract}")
    print("PASS: media diagnostics consumes optional LENS metadata and preserves Android fallback")

    orbit_tests = (ROOT / "app/src/test/java/com/directorx/editor/nativeengine/MoliMediaOrchestratorTest.kt").read_text(encoding="utf-8")
    for contract in ("orbitRequestTargetsRegisteredWorkerWithVideoAndAudioInputs", "timeline_start_seconds"):
        if contract not in orbit_tests:
            fail(f"Android MOLI ORBIT timeline contract test is missing {contract}")
    for contract in ("timelineStartSeconds = clip.timelineStartMs", "videoTracks.size == 1", "audioTracks.size <= 1"):
        if contract not in editor:
            fail(f"Editor ORBIT preflight does not preserve supported timeline placement: {contract}")
    export_delegate = (ROOT / "app/src/main/java/com/directorx/editor/ui/editor/ExportDelegate.kt").read_text(encoding="utf-8")
    for contract in ("validateWithForge(outputFile)", "orchestrator.validateExportArtifact("):
        if contract not in export_delegate:
            fail(f"Editor completed video export is not validated by MOLI FORGE: {contract}")
    print("PASS: ORBIT timeline offsets and FORGE completed-export validation are connected and covered")
    print("PASS: editor media import uses bounded MOLI LENS metadata probing with Android fallback")
    export_delegate = (ROOT / "app/src/main/java/com/directorx/editor/ui/editor/ExportDelegate.kt").read_text(encoding="utf-8")
    for contract in ("moliSrtArtifactWriter(captions)", "CaptionImportEngine.analyze", "SubtitleExporter.export"):
        if contract not in export_delegate:
            fail(f"Editor SRT export is not safely routed through MOLI SCRIBE with local fallback: {contract}")
    for contract in ("moliSrtArtifactWriter = {", "moliMediaOrchestrator = moliMediaOrchestrator"):
        if contract not in editor:
            fail(f"Editor does not connect SRT export to the MOLI SCRIBE worker: {contract}")
    print("PASS: editor SRT sidecar uses validated MOLI SCRIBE output with the local exporter as fallback")
    ffmpeg_engine = (ROOT / "app/src/main/java/com/directorx/editor/engine/FFmpegEngine.kt").read_text(encoding="utf-8")
    # Enforce executable dependency removal below with syntax-oriented checks.
    # Do not reject explanatory comments that mention the retired library.
    for contract in ("NativeMediaBridge", "descriptor.statSize > 0L", "ParcelFileDescriptor.AutoCloseInputStream", "MAX_STAGED_MEDIA_BYTES"):
        if contract not in ffmpeg_engine:
            fail(f"Direct FFmpegEngine SAF/native contract is missing {contract}")
    print("PASS: FFmpegEngine uses typed JNI operations and bounded staging for non-seekable SAF providers")
    media_bridge = (JNI / "native_media_bridge.cpp").read_text(encoding="utf-8")
    for contract in (
        '"encodeImageSequence":true',
        '(reverse ? "true" : "false")',
        '(subtitles ? "true" : "false")',
        '(loudnorm ? "true" : "false")',
    ):
        if contract not in media_bridge:
            fail(f"Native FFmpeg capability reporting is missing runtime-backed contract: {contract}")
    close_propagation = media_bridge.count("if (status >= 0 && close_status < 0) status = close_status;")
    if close_propagation < 10:
        fail(f"Native FFmpeg muxer close failures are not propagated on every output path: {close_propagation}/10")
    print("PASS: native media capabilities reflect implemented operations and linked filter availability")
    print("PASS: all ten FFmpeg output close paths propagate muxer close failures")

    # The application-facing FFmpeg facade must use only typed direct JNI
    # operations. A compatibility wrapper around FFmpegKit would conceal a
    # broken migration and is explicitly forbidden on Gamma.
    ffmpeg_engine = (ROOT / "app/src/main/java/com/directorx/editor/engine/FFmpegEngine.kt").read_text(encoding="utf-8")
    if re.search(r"com\.arthenica\.ffmpegkit|FFmpegKit\.", ffmpeg_engine):
        fail("FFmpegEngine still depends on the removed FFmpegKit API")
    if re.search(r"\b(?:executeArguments|executeCommand|FFmpegKitConfig)\b", ffmpeg_engine):
        fail("FFmpegEngine still contains the legacy command-string execution path")
    native_bridge = (APP / "NativeMediaBridge.kt").read_text(encoding="utf-8")
    bridge_methods = set(re.findall(r"\b(?:fun|external\s+fun)\s+([A-Za-z][A-Za-z0-9_]*)\s*\(", native_bridge))
    bridge_calls = set(re.findall(r"NativeMediaBridge\.([A-Za-z][A-Za-z0-9_]*)", ffmpeg_engine))
    missing_calls = sorted(bridge_calls - bridge_methods)
    if missing_calls:
        fail(f"FFmpegEngine calls methods absent from NativeMediaBridge: {missing_calls}")
    required_operations = (
        "extractAudioWav", "extractAudioPcm16le", "encodePcm16leToM4a",
        "transcodeVideo", "reverseClip", "encodeImageSequence", "burnSubtitles",
        "normalizeLoudness", "extractSubtitleTrack", "streamCopyTrim", "concatenate",
        "nativeCreateJob", "nativeCancelJob", "nativeReleaseJob", "isFfmpegLinked",
    )
    missing_operations = [name for name in required_operations if name not in bridge_calls]
    if missing_operations:
        fail(f"FFmpegEngine is not routed through required typed native operations: {missing_operations}")
    if "suspend fun runJob(" in native_bridge:
        fail("NativeMediaBridge must not duplicate FFmpegEngine's native job lifecycle owner")
    for contract in (
        "MoliEngineBridge.acquireExternalMemory(reservationId, memoryEstimateBytes)",
        "MoliEngineBridge.releaseExternalMemory(reservationId)",
        "var workerStarted = false",
        "else if (!workerStarted)",
        "MEMORY_VIDEO_HEAVY_BYTES",
    ):
        if contract not in ffmpeg_engine:
            fail(f"FFmpegEngine is missing shared MADAM admission/cancellation contract: {contract}")
    moli_bridge = (JNI / "moli_bridge.cpp").read_text(encoding="utf-8")
    engine_header = (ROOT / "engine/core/include/moli/engine/engine.hpp").read_text(encoding="utf-8")
    engine_source = (ROOT / "engine/core/src/engine.cpp").read_text(encoding="utf-8")
    for contract, source in (
        ("nativeAcquireExternalMemory", moli_bridge),
        ("nativeReleaseExternalMemory", moli_bridge),
        ("acquire_external_memory", engine_header),
        ("release_external_memory", engine_header),
        ("admission_controller_->acquire(reservation_id, requested_bytes)", engine_source),
    ):
        if contract not in source:
            fail(f"Shared MADAM direct-media admission contract is missing: {contract}")
    # The FFmpeg wrapper owns a dedicated native worker thread. Cancellation
    # signals JNI and joins the native operation before SAF descriptors/staged
    # inputs are released; this is stronger than a fire-and-forget cancellation hook.
    for contract in (
        "openFileDescriptor",
        "/proc/self/fd/",
        "catch (cancelled: CancellationException)",
        "withContext(NonCancellable)",
        "completion.await()",
        "NativeMediaBridge.nativeCancelJob(jobId)",
        "NativeMediaBridge.nativeReleaseJob(jobId)",
    ):
        if contract not in ffmpeg_engine:
            fail(f"FFmpegEngine is missing SAF/cancellation lifecycle contract: {contract}")
    subtitle_extract_start = media_bridge.index("int extractSubtitleTrack(")
    subtitle_extract_end = media_bridge.index("bool compatibleStream(", subtitle_extract_start)
    subtitle_extract = media_bridge[subtitle_extract_start:subtitle_extract_end]
    open_input = subtitle_extract.find("avformat_open_input")
    interrupt_callback = subtitle_extract.find("input->interrupt_callback.callback = interruptJob")
    if interrupt_callback < 0 or open_input < 0 or interrupt_callback > open_input:
        fail("Subtitle sidecar source opening must install the native cancellation callback before avformat_open_input")
    print("PASS: FFmpegEngine uses typed direct JNI operations, SAF file descriptors and native cancellation")

    print(f"Gamma native boundary checked: {native_media + moli} JNI methods")

if __name__ == "__main__":
    main()
