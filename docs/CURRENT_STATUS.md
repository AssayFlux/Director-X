# Director X — Alpha engineering status

**Active branch:** `Alpha`  
**Product:** Director X Android application  
**Status:** Engineering integration is substantial; release readiness is not established.

This document describes the current Alpha source tree. It supersedes older Gamma-only status snapshots and must not be interpreted as a claim that builds, tests, CI, emulator runs or device acceptance have passed.

## Product architecture

Director X is one Android application. MOLI is its internal C++20 orchestration and worker layer; MADAM is its memory management, admission and pressure-response subsystem.

| Area | Current source ownership |
|---|---|
| Android application, Compose editor and platform services | `app/` |
| MOLI portable engine and Android JNI | `engine/core/`, `app/src/main/cpp/` |
| MADAM native governor and Android policies | `MADAM/native/`, `MADAM/platform/android/` |
| Offline AI editing contracts and workflow | `app/src/main/java/com/directorx/editor/ai/` and related editor integration |
| Model catalogue and model tooling | `Models/`, `MADAM/models/`, `MADAM/tools/` |
| Upstream source snapshots | `third_party/` |
| Engineering documentation | `docs/` |

## Implemented foundations

- **Preview/editor:** Media3 composition playback, background composition construction, generation guards against stale compositions, deferred seek handling, decoder recovery, scrubbing/play-intent coordination and MADAM codec budgeting are present in source.
- **Native media:** Direct FFmpeg JNI bridge and six shared FFmpeg libraries, configured headers and manifests are present for `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`. This is source/package evidence, not proof of a successful current build or device runtime.
- **MOLI:** Android-hosted workers include PIXEL, VOX, VISION, VAD, YAMNET, OBJECTS, POSE, TRACK, FLOW, UPSCALE, CHROMA, DENOISE, BEAT, SCENE and GRANITE_EDIT. Native workers include LENS, ORBIT, FORGE, WAVE, SCRIBE and GRANITE. SAGE is a planner role, not a media Tool. Registration, dispatcher attachment, model readiness and device acceptance are separate states.
- **MADAM:** Native memory admission is compiled into the Android MOLI engine; Android memory-pressure callbacks, trim dispatch and resource budgets are connected to application subsystems. Granite TTM-R2 forecasting is advisory and never replaces deterministic live admission.
- **Offline AI editing:** The Alpha source contains versioned request/plan/patch contracts, local-source validation, source fingerprints, strict allowlisted operations, Granite plan decoding, MADAM/MOLI resource gating, canonical ProjectDocument application, revision-aware preview validation, undo/persistence integration and manual editing takeover.

## AI editing phase status

### Phase 1 — safe execution foundation
Substantial implementation exists: typed requests and operations, validation, revision checks, source identity, resource admission, MOLI execution/cancellation, canonical project mutation and editor undo/persistence integration.

Recent hardening: AI preview validation is cancellation-aware and uses scaled frame probes; cancelled/superseded Granite plans cannot be published; Granite JNI cancellation is reset before dispatch rather than inside native generation, so a cancellation racing with JNI startup cannot be erased; untrusted prompt/transcript text has Granite structural-token delimiters escaped before model input; AI application waits for the current Media3 composition rebuild and a persistence result; preview graph construction is serialized; the direct NativeMediaBridge cancellation path drains its worker before returning. Project saves now write a full-document commit journal in persistent non-backup storage before Room changes, then commit the autosave and clear the journal only after both stores succeed; interrupted journals are recovery candidates and managed-media GC scans their references. Recovery compares revision timestamps across journal, autosave temp and committed primary so a newer periodic snapshot wins over an older pending journal. Periodic autosaves reject older project revisions and no-op passes do not trigger stale Room mirrors; save timestamps are assigned when immutable snapshots are captured. Partial temps are retained but do not displace a complete copy. PIXEL and DENOISE image workers now close bitmap-allocation failure paths, and PIXEL output is fsynced before publication. Whisper's bounded MediaCodec decode now propagates coroutine cancellation instead of converting it into an empty transcript; Silero VAD closes partially allocated ONNX tensors on allocation failure; scene sampling and AI video-metadata probes participate in the shared codec budget, and scene sampling reports native worker progress. Specialist vision also recognizes common local image extensions when a `file://` URI has no resolver MIME type. Recent model-install hardening: bundled-model install markers are treated only as hints and every pinned SHA-256 is rechecked on the fast path; staged files and the install marker are fsynced before publication; replacement retains a rollback copy; startup restores a verified prior model if the process died between moving the old file and publishing the new one; and coroutine cancellation is checked during chunked copies and propagated without publishing a success marker. Static contract coverage was added for these failure paths. Remaining engineering/acceptance: fault-injected process-death verification of the journal across Room/autosave boundaries; resource declarations and cancellation audits for every worker; persistence/undo/redo workload validation; and consolidation of unused lifecycle paths. The bundled-model recovery path has static contract coverage but still needs the Code Quality workflow and device-level interruption tests.

### Phase 2 — offline analysis and planning
The current flow uses bounded local analysis and Granite 3.3 2B plan generation. Current signals include scene-change sampling, spectral-flux beat/onset analysis, bounded Silero VAD speech-activity intervals, YAMNet AudioSet event classification, English Whisper tiny.en where the verified runtime is available, and consent-gated smart-reframe analysis when available.

The AI-edit operation contract includes `PlaceClip`, `AddCaption`, `SetAudioGain`, `AddTransition`, `SetClipSpeed`, `AddClipEffect` and `SetClipTransform`; speed/reverse, allowlisted effects and geometric transforms compile into canonical `Clip` fields, with post-speed overlap and transition validation. The newly selected EfficientDet-Lite0, Pose Landmarker Lite, Silero VAD, YAMNet, SigLIP2 W8A16 and multilingual Whisper assets are not all active runtimes. Granite 3.3 2B's repository LFS payload has now been replaced with the exact IBM Q4_K_M artifact from immutable revision `5696108c96089f29893129f14ab5b1c66c32f3e2`; GitHub Actions independently verified the 1,545,303,328-byte file against SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`, uploaded it to LFS, and Alpha's pointer was read back and matched. Runtime/device acceptance remains outstanding. The Granite catalogue now lists the active verified publisher digest rather than the superseded intake LFS digest. Silero VAD now has a concrete Alpha adapter: pinned SHA-256 validation, bundled asset extraction, 16 kHz streaming-frame ONNX inference with recurrent state, five-minute bounded audio input, hysteresis-based speech intervals, native MOLI registration/admission, MADAM idle-session release, and AI-edit speech-activity evidence. This source integration is not yet tested or device-accepted. YAMNet now also has an Alpha TFLite adapter: checksum-verified bundled model and class-map installation, validated 16 kHz sliding-window tensors, 521-class event scores, native MOLI registration/admission, MADAM session release and compact AI-edit evidence. This source integration is not yet tested or device-accepted. EfficientDet-Lite0 and Pose Landmarker Lite now also have Alpha MediaPipe adapters: pinned checksum-verified bundled assets, bounded frame sampling, native MOLI registration/admission, MADAM task release, consent-gated inference and AI-edit object/pose evidence. MediaPipe disclosure was expanded and consent version bumped to 2. These source integrations are not yet tested or device-accepted. SigLIP2 and multilingual Whisper remain gated. Do not mark an intake model as integrated until weights, sidecars, provenance/licensing, adapter, readiness checks and runtime acceptance are complete. The Phase 2 and Granite provenance documents now consistently reflect the verified Alpha LFS object rather than the superseded intake digest.

### Phase 3 — preview, revision and manual takeover
The project preview, revision-bound patch path, stale-preview rejection, undoable project updates and manual editing takeover are present. AI apply now waits for the latest preview composition to commit and for persistence to report its outcome; it does not mark preview ready when a rebuild fails. Preview graph builds are serialized to avoid accumulating obsolete graphs during rapid manual edits. Validation probes the beginning, middle and final in-range positions using scaled frames on supported Android versions and can be cancelled between probes. These remain structural checks, not uninterrupted full-timeline playback or measured A/V synchronization. Preview/export parity and long-form repeated-revision recovery still require acceptance.

## Remaining engineering priorities

1. Keep model delivery fail-closed: the Alpha Code Quality workflow checks out source without downloading every LFS object. Both Android build and instrumentation jobs fetch the complete set of Android-packaged model payloads (Silero VAD, YAMNet and its class map, EfficientDet-Lite0, Pose Landmarker Lite, Whisper tiny.en, Kokoro/Piper TTS, SAM2 and SelfieSegmenter); the repository-only job fetches no model weights. Gradle rejects unresolved LFS pointer files before bundled assets are packaged. A Python regression contract protects this selective-fetch policy.
2. Complete transaction rollback/recovery and audit cancellation/resource declarations across every Android-hosted and native worker. The critical AI preview and native media cancellation paths are hardened, but this is not yet proof that every adapter is interruption-safe.
3. Extend typed AI-edit operations only when the canonical ProjectDocument, preview and export paths support the same semantics.
4. Route remaining media operations through MOLI where this adds admission, cancellation, progress or stable failure handling; retain direct typed native calls where they are already the safer boundary.
5. Complete user-visible progress and stable error mapping for native media operations.
6. Expand preview validation from sampled structural checks to full playback and A/V sync acceptance; verify preview/export parity.
7. Finish model-specific adapters and readiness contracts before enabling intake-only model inventory.
8. Reconcile all architecture and contributor docs to Alpha and the actual 18-worker catalogue.

## Verification and release boundary

No build, test, emulator run, physical-device acceptance, performance/thermal qualification, export parity acceptance or release approval is asserted here. These are the next verification stage after engineering work is complete. Model distribution, upstream licensing and Google Play delivery require their own explicit checks.
