# MOLI Android integration in Director X

Alpha integrates the shared MOLI C++20 orchestration core into the Director X Android application. The current worker catalogue contains **18 identities**: 11 Android-hosted Kotlin workers, six native workers and the SAGE planner role. Catalogue presence, native Tool registration, Android dispatcher attachment, model readiness, FFmpeg ABI readiness and device acceptance are separate states.

## Worker inventory

| Identity | Implementation | Boundary / availability |
|---|---|---|
| SAGE | Native deterministic planner role | Builds/validates worker plans; not an LLM and not a media Tool |
| PIXEL, VOX, VISION | Kotlin Android host adapters dispatched through JNI | Image processing, speech and consent/model-gated vision |
| TRACK, FLOW, UPSCALE | Kotlin Android host adapters dispatched through JNI | Tracking/stabilization analysis, interpolation and upscaling; model/runtime gated |
| CHROMA, DENOISE | Kotlin Android host adapters dispatched through JNI | Bounded colour/key descriptors and image/audio denoise paths |
| BEAT, SCENE, GRANITE_EDIT | Kotlin Phase 2 host workers | Beat/scene evidence and constrained AI edit workflow integration |
| WAVE, SCRIBE | Native registered Tools | Bounded PCM16 audio operations and subtitle artifact writing |
| LENS, ORBIT, FORGE | Native FFmpeg-dependent Tools | Media probing, timeline preflight/OTIO and completed-output validation |
| GRANITE | Native advisory memory forecaster | Bounded telemetry trend estimate; not Granite 3.3 2B and never authoritative for admission |

## Android host lifecycle

MoliMediaOrchestrator is the Android host dispatcher attached to MoliEngineBridge. Registered Android-hosted Tools fail closed when the dispatcher or required backend is unavailable. Keep the native job lifecycle, Android dispatcher, model readiness and capability availability distinct in UI and diagnostics.

## Media and worker boundaries

- **PIXEL:** bounded image processing through Android host services.
- **VOX / SCRIBE:** speech transcription and timestamped subtitle artifact writing. The available Whisper tiny multilingual path is English-only.
- **VISION:** consent/model-gated smart-reframe analysis.
- **TRACK:** object-region tracking and motion/stabilization analysis; analysis output does not itself commit a stabilization edit.
- **FLOW / UPSCALE:** model-backed interpolation and upscaling; unavailable until required model files/runtime are verified.
- **CHROMA:** bounded colour/key descriptors; editor transactions apply descriptors as undoable effects. It does not render flattened video.
- **DENOISE:** bounded image and audio denoise paths through the existing engines.
- **BEAT / SCENE:** local beat/onset and scene-change evidence; heuristic signals are not semantic guarantees.
- **GRANITE_EDIT:** participates in the constrained offline AI editing flow; Granite 3.3 2B model payload readiness remains a separate gate.
- **WAVE:** bounded PCM16 WAV processing and a guarded mixer bounce. The bounce only accepts supported eligible clips; it is not a general-purpose arbitrary-format audio renderer.
- **LENS:** staged media probing, not a general decode/encode service.
- **ORBIT:** validates source ranges and builds structured OTIO/preflight data. The richer Kotlin timeline/export path remains authoritative where the editor requires semantics not yet committed by ORBIT.
- **FORGE:** validates a completed export artifact; it does not perform the full render or mux.
- **GRANITE:** native bounded memory-trend forecasting; advisory only. It is distinct from IBM Granite TTM-R2 tooling and the Granite 3.3 2B editing model.
- **SAGE:** deterministic routing and input validation; no llama.cpp language model is implied by its presence.

## Direct FFmpeg Android runtime

The direct FFmpeg shared libraries, configured headers and per-ABI manifests are present in the repository for `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`. CMake validates provenance, ABI, hashes, SONAMEs and required headers before enabling FFmpeg-dependent native paths. The source/package presence is not equivalent to a successful current build, load on a device, or acceptance of every media operation.

Do not restore FFmpegKit command execution or bypass typed NativeMediaBridge validation. Keep SAF staging bounded, cancellation-aware and app-private until an artifact has passed validation and publication checks.

## Engineering boundaries

- Most editor/media behavior is not automatically routed through MOLI merely because a worker exists. Route operations where MOLI adds resource admission, cancellation, progress or stable lifecycle semantics; retain direct typed native calls where appropriate.
- Native job lifecycle events exist, and the direct NativeMediaBridge cancellation path now waits for worker completion before caller-owned SAF staging can unwind. User-visible granular progress and stable error categories are not universal across editor operations.
- Subtitle handling supports defined source/sidecar paths; it is not arbitrary subtitle transcoding for every embedded codec.
- Model catalogue files are not active runtime models until weights, sidecars, checksums, licensing/provenance, adapter, resource policy and readiness checks are complete.
- Source registration is not build verification or device acceptance.

## Verification boundary

Do not claim worker production readiness from catalogue presence or source integration alone. Release acceptance requires Android/native builds, relevant automated tests, model-integrity checks and supported-device validation for cancellation, malformed media, memory pressure, output integrity, playback and export behavior.
