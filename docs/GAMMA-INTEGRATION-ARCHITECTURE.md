> **Historical document — not current Alpha guidance.** This file records the earlier Gamma integration workstream and its branch-specific assumptions, workflow names, run IDs and implementation snapshots. The current engineering target is `Alpha`. For current source ownership, worker inventory, model readiness and remaining gaps, use [Current Alpha status](CURRENT_STATUS.md), [repository architecture](architecture/repository-integration.md) and [Android MOLI integration notes](../app/src/main/cpp/README.md). Do not execute Gamma-specific instructions from this historical record on Alpha.

# Director X Gamma — Unified Application and Internal Engine Architecture

**Target branch:** `Gamma`  
**Starting point:** existing `Gamma` branch at Alpha UI/application baseline  
**Purpose:** build one installable Director X Android application that preserves Alpha's user experience and uses the AssayFlux MOLI engine as an internal orchestration subsystem with reviewed, Android-compatible upstream workers.  
**Status:** Director X's internal orchestration core, Android CMake/JNI target, and five in-process Android MOLI workers (conditional FFmpeg-backed LENS, ORBIT and FORGE, native SCRIBE SRT writer, and bounded PCM16-WAV gain worker WAVE) are integrated at source level. LENS is used during media import when the direct FFmpeg runtime is present; ORBIT validates staged video/audio ranges and builds a bounded OTIO preflight document for OTIO export; FORGE validates completed video exports before they are marked complete; SCRIBE produces the editor's SRT sidecar with bounded artifact validation and the local subtitle exporter as fallback. SAF staging for LENS/ORBIT/WAVE is size-bounded and cancellation-aware. ORBIT's current document is a simplified one-video-lane/at-most-one-audio-lane preflight that preserves clip offsets and gaps; it does not model multiple overlapping lanes, effects, or automation, and is not a replacement for the full-fidelity Kotlin timeline serializer. FORGE is an export validation gate, not yet the render/mux orchestrator. File-path outputs from native FFmpeg media operations are staged in unique same-directory temporary files and atomically published after successful completion/close. WAVE remains a narrow PCM16 gain operation, not a general audio mixer. Remaining worker backends, FFmpeg ABI promotion, broader media pipeline routing, stable error categories, direct SAF/MediaStore output publication, and device acceptance are not yet complete. Bounded worker-level progress milestones are propagated through the MOLI engine, JNI and Kotlin event stream, where per-step progress is aggregated into a monotonic average across the submitted plan.

## 1. Branch and source boundaries

- Gamma is the integration branch. Its existing starting commit is the Alpha head; do not move or rewrite that existing ref.
- Alpha remains the UI/UX and application-behaviour reference. Do not modify Alpha.
- Beta remains the native FFmpeg/JNI implementation reference. Do not modify Beta.
- MOLI remains the orchestration/upstream-source reference. Do not modify MOLI.
- Reimplement or selectively adapt reviewed components into Gamma. Do not merge unrelated branch histories or copy whole repositories blindly.
- All integration commits for this work go directly to Gamma unless the owner explicitly changes that instruction.
- Preserve the latest verified FFmpeg ABI artifacts. ABI builds remain manual and must not be triggered automatically.

## 2. Correct interpretation of MOLI

MOLI is a central C++20 orchestration engine plus a catalogue of specialized worker roles and mirrored upstream projects. It is not itself a complete nonlinear editor and the presence of an upstream source mirror does not mean that its binary, model, Android port, or worker adapter is ready.

The current engine contract is:
- A host submits a JobRequest and a JobPlan, or supplies a JobPlanner.
- Engine preflights step identities, registered tools, supported input-schema constraints, and configured job/step/output budgets.
- Tools execute in plan order. Structured JSON outputs are retained by step ID and supplied to later tools through ToolContext.
- Failed steps can be retried up to configured limits; an unrecoverable failure stops later steps.
- Cancellation and lifecycle events are surfaced to the host.
- A memory admission controller reserves estimated memory before a worker attempt.

Important implementation boundaries:
- The current Engine executes plan steps sequentially; it is not yet a general parallel DAG scheduler.
- ToolRegistry must be populated before jobs start and treated as immutable during execution; it is not internally synchronized for concurrent mutation.
- Memory admission is an estimate-based admission mechanism, not a hard native allocation limit.
- The process runner is POSIX command execution, not an OS sandbox.
- Eight named AI/image/audio roles are command adapters and require separately installed executables/models; they are not turnkey implementations.
- SAGE is a planner, not a media worker. GRANITE is optional advisory telemetry, not a required application worker.

Gamma should preserve MOLI's useful job/tool/result contracts, validation, failure propagation, cancellation, resource admission, and event model, while replacing unsuitable host/process assumptions with Android-native adapters.

## 3. The 25 upstream source projects

The MOLI catalogue lists 25 mirrored upstream projects. They must be treated as individually optional dependencies, each with its own pinned revision, build, ABI, licence, security, and runtime acceptance review.

| # | Upstream project | Potential Director X role | Gamma policy |
|---:|---|---|---|
| 1 | GGML | AI tensor compute | Optional, only for selected local AI features |
| 2 | ONNX Runtime | On-device model inference | Optional; build only selected Android execution providers |
| 3 | llama.cpp | Local language-model inference/planning | Optional; SAGE integration only after device profiling |
| 4 | SentencePiece | Text tokenization | Optional dependency of selected language models |
| 5 | MediaPipe | Vision/media ML pipelines | Optional; verify Android-supported graph and delegates |
| 6 | FAISS | Vector similarity search | Optional; not required for core editing |
| 7 | whisper.cpp | Speech recognition | Optional transcription worker |
| 8 | Real-ESRGAN | Image/video upscaling | Optional enhancement worker |
| 9 | RIFE | Frame interpolation | Optional enhancement worker |
| 10 | SAM2 | Segmentation | Optional segmentation worker; assess model/runtime footprint |
| 11 | RNNoise | Audio denoising | Optional audio worker |
| 12 | spdlog | Native diagnostics | Core-support candidate |
| 13 | FlatBuffers | Structured serialization | Use only if a defined interchange/performance need exists |
| 14 | nlohmann-json | MOLI-compatible JSON payloads | Core orchestration dependency unless deliberately replaced |
| 15 | fmt | Formatting | Core-support candidate |
| 16 | Google Benchmark | Performance benchmarking | Development/test only |
| 17 | CLI11 | Command-line interfaces | Development/tooling only; not Android app runtime |
| 18 | GoogleTest | Native unit tests | Development/test only |
| 19 | Taskflow | Task graph/parallel execution | Evaluate for future bounded native parallelism; do not assume current Engine uses it |
| 20 | FFmpeg | Decode, filter, encode, mux | Core media runtime; direct libav* APIs, no shell/FFmpegKit |
| 21 | libplacebo | GPU video processing/colour | Optional; only after Android GPU/Vulkan compatibility tests |
| 22 | XNNPACK | CPU acceleration for ML | Optional, only when selected inference runtime uses it |
| 23 | OpenTimelineIO | Timeline interchange/model | Evaluate as interchange layer; define Director X timeline semantics separately |
| 24 | Open3D | 3D processing | Not required for core video editor; optional future feature |
| 25 | OpenCV | Image processing, tracking, vision | Optional worker dependency; build only required modules |

The structural 25/25 catalogue check, if green, proves only that directories exist. It does not prove that projects compile, are licensed for the intended distribution, are Android-compatible, or are enabled in the application.

## 4. Worker catalogue and execution model

Keep stable worker identities separate from concrete backend availability.

Current MOLI worker catalogue:
- ORBIT — timeline/project planning and interchange
- LENS — media probe/metadata
- PIXEL — image/frame operations
- WAVE — audio processing/mixing
- VOX — speech recognition/transcription
- SCRIBE — subtitle/caption generation
- SAGE — semantic planner (planner role, not Tool worker)
- VISION — scene/object understanding
- TRACK — tracking
- FLOW — frame interpolation
- UPSCALE — restoration/upscaling
- CHROMA — colour processing
- DENOISE — audio/image denoising
- FORGE — final render/mux/export validation
- GRANITE — optional advisory memory forecasting

A worker must be marked available only after its actual Android backend, required model/assets, ABI dependencies, input/output contract, cancellation behaviour, and tests are present. A catalogue entry is not proof of an installed worker.

## 5. Target Android architecture

### Presentation and platform layer (Kotlin)
- Preserve Alpha's Compose screens, navigation, theme, accessibility, project workflows, and user-facing editing semantics.
- Keep Android lifecycle, Activity Result APIs, permissions, SAF/MediaStore, content URI access, notifications, foreground-service policy, and preview surface integration in Kotlin.
- ViewModels submit typed job requests and observe lifecycle-safe job/event flows.
- UI must never know FFmpeg arguments, native pointers, worker process paths, or internal implementation details.

### Native application engine (C++)
- Own the Director X project/timeline model used for processing, job planning/validation, worker registry, dependency resolution, bounded scheduling, cancellation, progress aggregation, resource admission, and result publication.
- Provide a stable C ABI for JNI. Avoid exposing C++ STL or exceptions across JNI.
- Keep worker registry immutable while jobs are running.
- Define explicit bounded queues and concurrency limits; do not launch every worker concurrently by default.
- Use RAII for every FFmpeg and native resource.

### Android adapter and JNI
- Kotlin obtains Android-granted file descriptors/streams and passes descriptor handles plus metadata to native code.
- Native code uses descriptor-backed AVIO where appropriate; it must not assume a ContentResolver URI is a filesystem path.
- Outputs must support SAF/MediaStore descriptors, transactional temporary output, validation, and safe publication.
- JNI transports typed request/result/event data and cancellation; business logic stays in C++.

### Media backend
- FFmpeg is linked as libraries and called through libav* APIs.
- No FFmpegKit and no shell execution of ffmpeg/ffprobe.
- GPU/ML workers are optional plugins with explicit ABI/model/resource gates.
- Unsupported operations fail clearly; never silently route them to a hidden legacy backend.

## 6. Integration mapping

| Concern | Reference | Gamma implementation direction |
|---|---|---|
| Compose UI, navigation, accessibility | Alpha | Preserve and regression-test |
| Project/editor behaviour and project format | Alpha | Preserve compatibility; document schema |
| Native FFmpeg ABI/JNI and typed operation contracts | Beta | Port/review selected components; preserve artifact lock |
| Central Engine/Tool/ToolRegistry/JobPlanner | MOLI | Adapt into Android-safe C++ core |
| Worker codenames and structured JSON hand-off | MOLI | Preserve stable IDs and versioned schemas |
| Timeline semantics | Alpha + MOLI ORBIT/OTIO | Define canonical Director X timeline; OTIO is interchange, not automatic replacement |
| Memory admission/cancellation/events | MOLI + Beta | Combine into one job lifecycle and resource policy |
| Process-backed adapters | MOLI | Do not use as Android production backend; replace with in-process/native adapters or isolated Android services where justified |
| AI models/upstream libraries | MOLI catalogue | Enable one feature at a time after Android ABI, model, license, memory, latency, and battery validation |

## 7. Required end-to-end product workflow

The first complete Gamma milestone is a reliable basic editor, not all 25 upstream projects enabled:

1. Install and launch the Android app.
2. Create, rename, save, reopen, and delete a project.
3. Import video, audio, and images through Android document/media pickers.
4. Probe media and generate thumbnails/proxies where needed.
5. Build a multi-track timeline and preview it.
6. Trim, split, reorder, transform, and adjust clip/audio properties.
7. Save and restore project state without losing references.
8. Export a valid video through the native engine.
9. Publish output through SAF/MediaStore and reopen it in Android.
10. Cancel jobs, recover from errors, and preserve the project.
11. Verify memory pressure, long media, rotation/background lifecycle, and device compatibility.

Only after this workflow passes should optional workers be enabled progressively: transcription/captions, segmentation/tracking, denoise, interpolation, upscale, colour, and local AI planning.

## 8. Acceptance gates

A Gamma feature is complete only when all applicable gates pass:
- Source implementation and API/schema review.
- Android NDK/CMake build for the intended ABI set.
- Native unit tests and sanitizers where supported.
- JNI contract and lifecycle tests.
- Instrumented Android device/emulator tests.
- Real media fixture tests with output decode/probe validation.
- Cancellation, failure, memory pressure, SAF output, and process-death tests.
- UI regression/accessibility tests against Alpha's behaviour.
- Licence/provenance/security review for each shipped upstream dependency.
- Release packaging and install/upgrade validation.

Do not infer app readiness from source presence, successful compilation alone, or an upstream directory audit.

## 9. Initial implementation sequence

1. Freeze Gamma's Alpha-based UI/application baseline and record screen/flow acceptance tests.
2. Produce a source-level port map from Beta: native bridge, FFmpeg ABI packaging, typed contracts, implemented operations, and known gaps.
3. Adapt MOLI's core orchestration interfaces into an Android-safe C++ library without its POSIX process runner as the default execution mechanism.
4. Register only the first in-process workers: LENS, WAVE, ORBIT, and FORGE, using direct FFmpeg library calls and the chosen timeline model.
5. Connect Kotlin ViewModels to typed job submission, event/progress streams, cancellation, and results.
6. Complete SAF descriptor I/O and transactional output publication.
7. Implement remaining core editing operations and validate parity with Alpha.
8. Add optional upstream projects one at a time behind capability and resource gates.
9. Run full device acceptance and only then enable production capability flags.

## 10. Current evidence and limitations

This status reflects source inspection of Gamma and the latest observed Gamma Integration workflow run. It distinguishes source integration from ABI/runtime and device acceptance.

### Integrated into Gamma

- MOLI portable `Engine`, `ToolRegistry`, job/step/result/event contracts, schema preflight, retry and cancellation source.
- MOLI memory governor/admission controller and Android-enabled `/proc` memory telemetry.
- Stable 15-entry MOLI worker identity catalogue; availability is derived from concrete registered `Tool` instances.
- Android CMake/JNI targets for the shared MOLI core and the direct FFmpeg media bridge. Host POSIX process runners and command-backed adapters remain excluded from the APK.
- Kotlin MOLI job bridge with pre-registration, cooperative cancellation, and structured native job results.
- Five concrete Android MOLI workers: `LENS`, `ORBIT`, and `FORGE`, registered only when the pinned direct FFmpeg runtime is linked; `SCRIBE`, an always-available in-process SRT writer; and `WAVE`, an in-process PCM16 WAV gain processor. LENS probes staged app-private media using libavformat/libavcodec and validates its input root. ORBIT probes bounded staged video/audio inputs, validates source ranges and root confinement, and returns a simplified OTIO preflight document with a sequential video lane and at most one audio lane; it preserves offsets and gaps within those supported lanes, but does not model multiple lanes, effects, transitions, or automation, and the Kotlin serializer remains authoritative for full timeline fidelity. FORGE validates completed video exports inside an app-private root, checking container, duration, codecs, stream presence and required output contract before the editor marks a render complete; it is a validation gate, not a renderer or muxer. SCRIBE validates timestamped segments, bounds segment count/output size, writes only within the app-private output root, refuses overwrite, and supports cooperative cancellation. WAVE accepts bounded PCM16 RIFF/WAVE inputs (1–8 channels, 8–192 kHz, up to 128 MiB), applies bounded gain, and publishes a non-overwriting WAV output within its allowed root. It is not yet a general-purpose audio decode/mix/effects worker. SCRIBE and WAVE write to private staging paths and atomically publish complete artifacts without overwriting an existing destination. The shared Android Kotlin bridge serializes MOLI jobs and caps active-plus-waiting submissions at four; native-side parallel scheduling remains outstanding. `MediaDiagnosticsProbe` invokes LENS when its FFmpeg runtime is available and retains Android `MediaExtractor` diagnostics as the fallback; native probe metadata supplements missing duration/media-kind information.
- Editor media import uses LENS metadata when that worker is ready, with Android metadata retrieval as the fallback. LENS staging is bounded.
- `FFmpegEngine.kt` uses typed `NativeMediaBridge` operations for WAV/PCM extraction, PCM-to-M4A encoding, proxy/transcode, reverse, image-sequence encoding, subtitle burn/extraction, loudness normalization, stream-copy trim, and concatenation. FFmpegKit imports and AAR calls have been removed from this facade.
- Non-seekable SAF descriptors are staged to a bounded app-private file before direct FFmpeg operations. Coroutine cancellation is forwarded to native media jobs.
- Gamma-only `Gamma Integration` workflow: JNI contract validation, host FFmpeg-header syntax checks, MOLI host build/tests, Android QA unit tests/lint, QA APK assembly/artifact upload, and a manual one-ABI-at-a-time native build lane. Ordinary pushes do not trigger ABI builds.

### Not yet integrated or verified

- `LENS`, `ORBIT`, `FORGE`, `SCRIBE`, and `WAVE` have concrete Android `Tool` registrations when their runtime gates are met. ORBIT is currently a media-range/OTIO preflight adapter rather than the complete project/timeline execution backend; FORGE is an output validator rather than a render/mux backend. WAVE is limited to PCM16 WAV gain. These workers have not yet been proven across the Android ABI matrix and real devices. `PIXEL`, `VOX`, `VISION`, `TRACK`, `FLOW`, `UPSCALE`, `CHROMA`, `DENOISE`, and optional `GRANITE` remain unavailable in the Android registry until real Android adapters and acceptance tests are implemented. `SAGE` remains a separate planner and is not registered as a worker.
- The Android editor's typed FFmpeg operations still call `directorx_media` directly. Media probing, bounded OTIO preflight, completed-video export validation, SRT caption-file writing, and the narrow PCM16 WAV gain operation have Android MOLI worker implementations; the existing editor audio/video processing operations are not yet generally routed through those workers. FORGE validates completed video artifacts but does not yet own render/mux orchestration. Native FFmpeg file-path operations now use transactional staging/publication; this does not yet provide direct SAF/MediaStore descriptor output.
- The six pinned FFmpeg shared libraries and matching configured headers have not yet been promoted for the Android ABI matrix. CMake now requires the build manifest and verifies ABI, FFmpeg release/source-tree identity, NDK/API compatibility, LGPL-only policy flags, and SHA-256 for all six libraries before linking. Until a manual ABI build is verified and packaged, CMake deliberately builds a diagnostic-only media stub and no FFmpeg-backed worker is available.
- The workflow's host syntax checks and host MOLI tests do not prove an Android ABI binary loads on a device. The manual ABI lane remains intentionally skipped unless explicitly dispatched for one ABI.
- Native FFmpeg file-path media operations (stream-copy trim, subtitle extraction/burn-in, concatenation, audio extraction/encoding, video transcode, image-sequence encode, reverse, and loudness normalization) now write to unique same-directory staging files and atomically publish only after successful completion and muxer close. Direct `avio_closep` paths and RAII-owned muxers propagate close failures, preventing publication after a failed flush/close. Worker-level progress milestones are carried from `ToolContext.report_progress` through `EngineEvent`, JNI and `MoliJobEvent`; LENS, ORBIT, FORGE, SCRIBE and WAVE emit bounded progress updates. Stable error categories and direct SAF/MediaStore descriptor publication remain outstanding; Kotlin aggregates per-step progress into a monotonic plan-level fraction.
- Subtitle extraction currently stream-copies the selected subtitle codec; it does not convert arbitrary embedded subtitle codecs into VTT/SRT. Unsupported codecs must fail clearly until conversion is implemented.
- Real-device acceptance is still required for SAF provider variants, cancellation during long jobs, reverse/transcode output validity, audio preservation, subtitle operations, memory pressure, lifecycle/process death, and supported ABI loading.
- The 25 upstream source directories remain optional source mirrors, not 25 production-ready Android workers. Each requires its own build, ABI, model, licence, security, memory, and runtime acceptance review.

### Latest test evidence

- Gamma Integration run `51731667418`: JNI symbol checks, both host FFmpeg JNI syntax checks, MOLI host build, and MOLI host tests passed. Android QA failed at `compileQaKotlin`: the nine relocated MADAM Kotlin files were added through `AndroidSourceSet.java`, which AGP 9 built-in Kotlin does not use for additional Kotlin roots.
- Corrected `app/build.gradle.kts` to add MADAM main and test roots through `AndroidSourceSet.kotlin.directories`, following the AGP 9 migration guidance. Added a validator guard so the source-set wiring cannot silently regress.
- Gamma Integration run `51732251893` checked the corrected source-set configuration but its host validator failed on a false positive: a migration comment mentioned FFmpegKit even though there were no FFmpegKit imports or calls. The validator now checks actual import/call tokens instead.
- The follow-up Gamma Integration run `51732587963` is pending at the time of this update. Android QA for the earlier run and the manual ABI lane have not established a passing APK or device runtime. ABI compilation remains manual by design.

A feature is complete only after its Android adapter, runtime dependencies, real-media tests, cancellation/error handling, and device acceptance gates pass. Source presence or host compilation alone is not sufficient.
