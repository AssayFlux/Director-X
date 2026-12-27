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
- **MOLI:** Android-hosted workers include PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA, DENOISE, BEAT, SCENE and GRANITE_EDIT. Native workers include LENS, ORBIT, FORGE, WAVE, SCRIBE and GRANITE. SAGE is a planner role, not a media Tool. Registration, dispatcher attachment, model readiness and device acceptance are separate states.
- **MADAM:** Native memory admission is compiled into the Android MOLI engine; Android memory-pressure callbacks, trim dispatch and resource budgets are connected to application subsystems. Granite TTM-R2 forecasting is advisory and never replaces deterministic live admission.
- **Offline AI editing:** The Alpha source contains versioned request/plan/patch contracts, local-source validation, source fingerprints, strict allowlisted operations, Granite plan decoding, MADAM/MOLI resource gating, canonical ProjectDocument application, revision-aware preview validation, undo/persistence integration and manual editing takeover.

## AI editing phase status

### Phase 1 — safe execution foundation
Substantial implementation exists: typed requests and operations, validation, revision checks, source identity, resource admission, MOLI execution/cancellation, canonical project mutation and editor undo/persistence integration.

Remaining engineering/acceptance: failure transaction recovery, comprehensive resource declarations, cancellation coverage for every stage, persistence/undo/redo workload validation and removal or consolidation of duplicate lifecycle paths where still unused.

### Phase 2 — offline analysis and planning
The current flow uses bounded local analysis and Granite 3.3 2B plan generation. Current signals include scene-change sampling, spectral-flux beat/onset analysis, English Whisper tiny.en where the verified runtime is available, and consent-gated smart-reframe analysis when available.

The AI-edit operation vocabulary is intentionally limited to `PlaceClip`, `AddCaption`, `SetAudioGain` and `AddTransition`. The newly selected EfficientDet-Lite0, Pose Landmarker Lite, Silero VAD, YAMNet, SigLIP2 W8A16 and multilingual Whisper assets are not all active runtimes. Granite 3.3 2B requires a verified model payload; the staged repository GGUF checksum does not match the importer's accepted artifact. Do not mark an intake model as integrated until weights, sidecars, provenance/licensing, adapter, readiness checks and runtime acceptance are complete.

### Phase 3 — preview, revision and manual takeover
The project preview, revision-bound patch path, stale-preview rejection, undoable project updates and manual editing takeover are present. The preview validator now probes the beginning, middle and final in-range source positions for each video clip; this is still bounded structural evidence, not uninterrupted full-timeline playback or measured A/V synchronization. Preview/export parity and long-form repeated-revision recovery still require acceptance.

## Remaining engineering priorities

1. Keep model delivery fail-closed: CI must fetch LFS objects and Gradle must reject unresolved pointer files before model assets are packaged.
2. Complete transaction rollback/recovery and stage-by-stage cancellation/resource declarations in the AI edit workflow.
3. Extend typed AI-edit operations only when the canonical ProjectDocument, preview and export paths support the same semantics.
4. Route remaining media operations through MOLI where this adds admission, cancellation, progress or stable failure handling; retain direct typed native calls where they are already the safer boundary.
5. Complete user-visible progress and stable error mapping for native media operations.
6. Expand preview validation from sampled structural checks to full playback and A/V sync acceptance; verify preview/export parity.
7. Finish model-specific adapters and readiness contracts before enabling intake-only model inventory.
8. Reconcile all architecture and contributor docs to Alpha and the actual 18-worker catalogue.

## Verification and release boundary

No build, test, emulator run, physical-device acceptance, performance/thermal qualification, export parity acceptance or release approval is asserted here. These are the next verification stage after engineering work is complete. Model distribution, upstream licensing and Google Play delivery require their own explicit checks.
