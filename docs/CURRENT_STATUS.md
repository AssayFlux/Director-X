# Gamma — Director X integration status

**Branch:** `Gamma`  
**Purpose:** unified application integration and validation  
**Status:** integration work in progress; not a release candidate

Director X is one Android application. Alpha supplies the application experience and UI/UX baseline. AssayFlux MOLI supplies the internal orchestration-engine lineage and worker contracts. MOLI is not a second app or a parallel product tree. Gamma integration work must not modify Alpha, Beta or MOLI.

## Canonical repository responsibilities

| Responsibility | Canonical location |
|---|---|
| Android app, Compose UI/UX, navigation and platform services | `app/` |
| Portable orchestration engine | `engine/core/` |
| Host-only POSIX runtime and command adapters | `engine/host/` |
| Android JNI and native platform adapters | `app/src/main/cpp/` |
| Engine tests and package consumer | `tests/engine/` and `MADAM/native/tests/` |
| Shared brand and visual assets | `Assets/` |
| Native memory governor and admission | `MADAM/native/` |
| Android memory budgets, cache policies and trim dispatch | `MADAM/platform/android/` |
| Memory prediction model and model tooling | `MADAM/models/` and `MADAM/tools/` |
| MADAM policy and integration tests | `MADAM/tests/` |
| Upstream source snapshots | `third_party/` |
| Product and engineering documentation | `docs/` |
| Upstream licence texts | `Licences/Upstream/` |
| Per-tool notices | `Notices/Upstream/<tool>/` |
| Per-tool acknowledgements | `Acknowledgements/Upstream/<tool>/` |

Android runtime assets under `app/src/main/assets/` and Android resources under `app/src/main/res/` remain in the app module. They are not duplicates of the repository-level shared `Assets/` directory.

## Engine and Android integration status

1. The Android Kotlin/JNI bridge supports typed MOLI job submission, cooperative cancellation, structured step results, worker-catalogue discovery, and drainable per-step lifecycle events delivered to an optional Kotlin callback while a job runs. The WAVE Audio Mixer bounce now surfaces job progress in editor state; most other editor workflows still log lifecycle events rather than showing progress, and step events are not a universal percentage contract.
2. The Android MOLI registry includes the eight JNI-dispatched host adapters PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA and DENOISE, plus native SCRIBE and WAVE; FFmpeg-backed LENS, ORBIT and FORGE remain conditional on the direct FFmpeg runtime. SCRIBE is connected to editor SRT/WebVTT artifact writing. WAVE remains a bounded PCM16 RIFF/WAVE worker rather than the general audio-processing backend, but its MIX operation is now exposed in the Audio Mixer for up to 16 eligible audible clips, honoring mute/solo, track/clip gain and timeline offsets. The bounce is imported as a new undoable AUDIO clip via the validated editor media-import path and a separate WAV copy is published through MediaStore. The UI disables the action unless both the native WAVE Tool and verified direct FFmpeg runtime are ready. Trimmed/retimed/reversed/faded/panned/effected clips are explicitly refused by the bounce planner. DENOISE invokes the existing measured DeepFilterNet/spectral-gate engine for audio and the bounded still-image filter for image inputs. CHROMA returns bounded colour/key descriptors and is connected to Auto Color/background-key editor actions as undoable effects; it does not render flattened video.
3. LENS and WAVE SAF staging uses bounded copies, cancellation checks between reads, and partial-file cleanup. Native WAVE parsing validates RIFF boundaries and rejects duplicate format/data chunks. These source-level checks do not replace Android runtime/device acceptance.
4. The host runtime uses POSIX process execution and command-backed adapters. These are host-only and must not be linked into the Android APK.
5. Direct FFmpeg 9.1 source is vendored under `third_party/Media/Codecs/FFmpeg/`. The build script now emits schema-2 manifests with per-library SHA-256 hashes and loader SONAMEs, packages both linker and DT_NEEDED filenames, validates 16 KB LOAD alignment and dependency closure, and CMake rejects packages without the exact pinned source/NDK/API provenance. Two Gamma-only push workflows are now defined: the FFmpeg workflow builds/promotes all four ABIs, while the separate app/JNI workflow covers subsequent scoped source changes. All four FFmpeg 9.1 packages have been built and promoted in commit `bc059f6ad`; their schema-2 manifests, source-tree hash, NDK/API, six library hashes, SONAME filenames and required headers passed the promotion gate. The first Gradle/unit-test/Android packaging verification is running; device acceptance and runtime media acceptance remain outstanding.
6. Kotlin `FFmpegEngine.kt` has been migrated to typed direct JNI operations; its legacy command-string API deliberately rejects raw commands. Operation parity, granular progress/error mapping, transactional publication and real-device validation remain outstanding.
7. Upstream projects in `third_party/` are independently licensed source mirrors. Their presence does not prove they compile, package or run on Android.

## MADAM memory safety boundary

MADAM is the single subsystem for memory telemetry, forecasting, admission/allocation policy, pressure response, reclamation and platform integration. GRANITE's current native implementation is a bounded least-squares telemetry forecaster, not the IBM Granite TTM-R2 model. Its forecast is advisory. Live OS telemetry and deterministic admission policy remain authoritative. A missing, invalid or low-confidence prediction must never block normal operation, raise a memory budget or approve unsafe work.

MADAM owns the native memory governor, Android memory budgets and trimming policies, process-exit memory diagnostics, Granite telemetry tooling, model artifacts and focused tests. The native CMake targets and Android Gradle source sets include MADAM-owned source roots; the Kotlin package namespace remains compatible with existing app call sites.

## Preservation and build policy

- Preserve Alpha UI/UX, app identity, signing records, privacy/legal/release content and user-data compatibility.
- Preserve upstream source, model cards, checksums, notices, licences and provenance.
- Keep host worker binaries, POSIX adapters and Python deployment tooling out of Android runtime packaging.
- Run ABI builds only through the path-scoped Gamma workflow; do not build or promote ABI artifacts on Alpha, Beta, pull requests or unrelated paths. Retain and inspect the latest verified artifacts.
- Do not modify Alpha, Beta or MOLI branches.
- Do not claim a build, test, device acceptance or release gate passed unless its run and artifacts were inspected.

## Remaining integration sequence

1. Extend the WAVE progress-state pattern to the remaining MOLI editor workflows, define stable percentage/progress semantics for native media operations, and map low-level failures to user-facing error categories.
2. Route remaining editor media operations through MOLI. FORGE currently validates completed export artifacts after the normal render/verifier path; a native FFmpeg render/mux implementation and transactional publication remain conditional on the verified per-ABI FFmpeg runtime.
3. Extend WAVE beyond PCM16 WAV only where the editor requires additional codecs or non-destructive effect parity; the guarded PCM16 timeline-bounce workflow is now connected.
4. Android-safe host adapters for PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA and DENOISE are registered and dispatched through JNI. CHROMA recommendations are connected to undoable editor actions. Remaining work is worker-level and end-to-end application workflow tests, including cancellation, model readiness and output integrity.
5. Inspect the successful four-ABI promotion commit `bc059f6ad` and the active `.github/workflows/gamma-android-verify.yml` Gradle/native verification run. The separate Android workflow covers subsequent scoped app/JNI changes.
6. Wire MADAM policies to relevant Android media and worker admission points; verify backpressure and low-memory recovery.
7. Add worker-level contract, cancellation, failure, output-integrity and application workflow tests; then validate Android packaging and real-device behavior.

No Android build, ABI build, emulator test, device acceptance or release approval is claimed by this status record.
