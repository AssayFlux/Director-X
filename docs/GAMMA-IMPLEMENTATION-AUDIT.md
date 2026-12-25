# Gamma implementation audit — Alpha UI/UX + MOLI + native media

**Repository:** `AssayFlux/Director-X`  
**Target branch:** `Gamma`  
**Audit baseline:** Gamma head `b8b2fa0d6ab20b0786532487938d4f9988a2e40d`  
**Reference baselines:** Alpha `b760ca04b597af4525644af0479c06b5ecbe7dd7`; Beta `b9ad47e0ca55e97bf69ac476f589b7af49b12928`; MOLI `1cc88ab0bced227f01e4517abcb952878f86b328`  
**Change scope:** Gamma only. This document records a source audit and implementation sequence; it does not claim runtime acceptance.

## 1. Branch status

Gamma already exists. The attempted branch creation returned GitHub's `Reference already exists`; no branch was overwritten or recreated. Gamma is the integration line. Alpha, Beta, and MOLI remain read-only references for this work.

## 2. Alpha UI/UX integration status

A recursive tracked-tree comparison of Alpha and Gamma found:

- 1,102 shared paths.
- 14 shared paths with different blob content.
- Zero Alpha-only paths.
- 27 Gamma-only paths.
- No changed paths under `app/src/main/java/com/directorx/editor/ui/`.

Gamma therefore contains the complete Alpha application/UI path set at the compared baseline, with the Compose UI files byte-identical to Alpha. Gamma's differences are the MOLI integration additions and a small number of non-UI changes. Do not wholesale-copy Alpha's UI again. Preserve Gamma's existing screen/navigation/theme/project UX and run UI regression tests against Alpha.

## 3. MOLI integration status

Gamma currently compiles the following source into its Android NDK project:

- MOLI `engine.hpp` / `engine.cpp`: JobRequest, JobPlan, Tool, ToolRegistry, JobPlanner, validation, retry, cancellation, structured results and lifecycle events.
- MOLI `memory_manager.hpp` / `memory_manager.cpp`: memory pressure classification, estimated-memory admission and reservation primitives.
- MOLI `workers.hpp`: stable worker identity catalogue.
- nlohmann/json 3.12.0 single-header dependency and its MIT license.

Android CMake currently builds `moli_engine` as a static C++20 library and `directorx_moli` as a JNI shared library. The application Gradle configuration selects four ABIs: arm64-v8a, armeabi-v7a, x86 and x86_64.

**Important incomplete integration:** the JNI bridge currently exposes only engine information and the worker catalogue. It reports zero registered workers and every worker as unavailable. Kotlin's `MoliEngineBridge` can query those two diagnostics, but there is no typed job submission/cancellation/event API, no Hilt-provided engine service, and no concrete Android worker registration. The engine source is linked; the central engine is not yet driving app work.

MOLI's execution model is sequential plan-step execution with structured JSON hand-off, retries, cancellation and memory admission. It is not currently a general parallel DAG scheduler. Its registry must be populated before jobs begin and remain immutable while jobs execute.

## 4. The 25 upstream projects: integration policy

MOLI mirrors 25 upstream projects. A mirrored source directory is not a built Android library or a registered worker. Each project must be separately pinned, reviewed, built for the required Android ABIs, attributed, resource-profiled and acceptance-tested.

| # | Upstream | Intended role | Gamma status/policy |
|---:|---|---|---|
| 1 | GGML | AI tensor compute | Not integrated; optional |
| 2 | ONNX Runtime | On-device inference | Not integrated; optional selected execution providers only |
| 3 | llama.cpp | Local language model / SAGE planning | Not integrated; optional |
| 4 | SentencePiece | Tokenization | Not integrated; optional model dependency |
| 5 | MediaPipe | Vision pipelines | Not integrated; optional |
| 6 | FAISS | Vector similarity | Not integrated; not core-editor requirement |
| 7 | whisper.cpp | Speech recognition | Not integrated; optional VOX worker |
| 8 | Real-ESRGAN | Upscaling | Not integrated; optional UPSCALE worker |
| 9 | RIFE | Frame interpolation | Not integrated; optional FLOW worker |
| 10 | SAM2 | Segmentation | Not integrated; optional VISION/segmentation feature |
| 11 | RNNoise | Audio denoising | Not integrated; optional DENOISE worker |
| 12 | spdlog | Native logging | Not integrated; evaluate before adding |
| 13 | FlatBuffers | Serialization | Not integrated; only if a concrete interchange need exists |
| 14 | nlohmann-json | MOLI payloads | Integrated in the MOLI core |
| 15 | fmt | Formatting | Not integrated; optional support dependency |
| 16 | Google Benchmark | Benchmarking | Not integrated; development-only |
| 17 | CLI11 | CLI | Not integrated; not APK runtime |
| 18 | GoogleTest | Native tests | Not integrated in Android app target; test-only candidate |
| 19 | Taskflow | Parallel task execution | Not integrated; evaluate after bounded scheduler design |
| 20 | FFmpeg | Media decode/filter/encode/mux | Not integrated into Gamma CMake; must be linked as libraries and called via libav* APIs |
| 21 | libplacebo | GPU processing/colour | Not integrated; optional after Android GPU/Vulkan validation |
| 22 | XNNPACK | ML acceleration | Not integrated; optional selected runtime dependency |
| 23 | OpenTimelineIO | Timeline interchange | Not integrated; evaluate against Director X project/timeline semantics |
| 24 | Open3D | 3D processing | Not integrated; not required for core editor |
| 25 | OpenCV | Image processing/tracking | Not integrated; optional selected modules |

The 15 MOLI codenames (including planner SAGE and optional GRANITE) are worker/role identities, not 15 proven implementations. Do not set availability true until the backend is actually registered and accepted on Android.

## 5. Native media gap: Beta is the reference, not a dependency

Gamma's app CMake currently includes only the MOLI engine and JNI diagnostics. It does not include Beta's standalone FFmpeg C runtime, native media JNI implementation, RAII helpers, subtitle filter, typed native media contracts, or operation dispatcher.

Gamma's Kotlin application still contains the Alpha-derived FFmpeg/media processing paths. Consequently, Gamma is not yet a C++/FFmpeg-native editor, even though its MOLI core is linked.

The next media integration must selectively port and adapt Beta's implementation into Gamma:
- Preserve the pinned FFmpeg 9.0.2 source/configuration and the verified four-ABI runtime artifacts; do not rebuild ABI artifacts automatically.
- Combine MOLI orchestration and the FFmpeg JNI/runtime in a coherent native target without duplicate JNI library names or duplicate ownership of job IDs/cancellation.
- Register LENS/WAVE/FORGE and ORBIT only when concrete in-process Android implementations exist.
- Use direct FFmpeg `libav*` APIs; do not use FFmpegKit or shell/process invocation.
- Implement descriptor-backed Android input/output for SAF and MediaStore. A ContentResolver URI is not a filesystem path.
- Use one job lifecycle and cancellation model, and report real progress.
- Keep Kotlin responsible for UI, lifecycle, permission/SAF grants, MediaStore publication, preview surfaces and Android foreground-service integration.

MOLI's POSIX process runner and command-backed adapters must not be linked into the Android app as a shortcut. Their host assumptions and external executable/model dependencies do not make them Android workers.

## 6. Product integration sequence

1. Freeze the Alpha-equivalent Gamma UI/UX and add screen/flow regression coverage.
2. Add a typed Kotlin-to-JNI MOLI job API, native job ownership, cancellation, event/progress delivery and Hilt integration.
3. Port Beta's standalone FFmpeg 9.0.2 runtime and native media contracts into Gamma without rebuilding the locked ABI artifacts.
4. Implement the first actual in-process workers: LENS (probe), WAVE (audio), ORBIT (timeline/project validation/interchange) and FORGE (render/export), using Android-safe adapters and direct libav* calls.
5. Implement SAF/MediaStore descriptor I/O, transactional output publication, resource admission and bounded execution.
6. Route existing editor workflows through typed native jobs, one operation at a time; remove a Kotlin legacy path only after parity tests pass.
7. Add optional AI/vision/audio upstreams individually, behind capability, ABI, model-download, memory, battery and licence gates.
8. Run end-to-end device acceptance for create/import/edit/save/reopen/export/cancel/recovery and Alpha UX parity.
9. Verify signing, notices, release packaging and install/upgrade behaviour.

## 7. Acceptance rules

A worker is available only when its Android implementation, ABI dependencies, model/assets (if any), input/output contract, resource limits, cancellation, error mapping and tests are complete. A successful CMake compile or a catalogue entry is not runtime acceptance.

Required gates include:
- Android CMake/NDK build for all shipped ABIs.
- Native unit tests and sanitizer coverage where supported.
- JNI contract and lifecycle tests.
- Instrumented device/emulator tests.
- Real media fixtures with output probe/decode validation.
- SAF/MediaStore, cancellation, memory pressure and process-death tests.
- UI regression/accessibility checks against Alpha.
- Per-dependency licence/provenance and security review.
- Release AAB signing and install/upgrade validation.

No build, device test, release-signing verification or worker acceptance is claimed by this source audit.
