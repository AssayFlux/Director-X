# Director X — Unified MOLI + MADAM + Offline AI Editing Integration Plan

**Target branch:** Alpha  
**Audit baseline:** Alpha `e0cf6e9c8f5433206d82a67143e112772df378a7`  
**Status:** The foundational three-phase offline AI-editing path is implemented on Alpha: validated requests/plans, MADAM/MOLI admission, bounded local analysis, Granite 3.3 2B planning, canonical ProjectDocument application, editor preview, revision patches and manual takeover are wired. This is not a release-readiness claim. Physical-device acceptance, CI, model provenance/licensing gates, specialist-model adapters, full semantic analysis, preview/export parity and long-form reliability remain outstanding. See [the three-phase implementation record](AI_EDITING_THREE_PHASE_IMPLEMENTATION.md), [Phase 2 implementation details](AI_EDITING_PHASE2.md), and [Phase 3 validation contracts](AI_EDITING_PHASE3.md).

## 1. Product contract

Director X must retain two first-class workflows:

1. **Manual Editing** — the existing editor remains fully usable. Every edit is represented in the canonical project/timeline model and executed through the established media pipeline.
2. **AI Editing — “Let AI handle the editing”** — the user describes the desired result. On-device AI analyses the selected media, makes editorial decisions, creates a complete editable timeline, applies the selected operations, and produces a playable preview. The user can then:
   - **Export** the preview/project when satisfied; or
   - **Ask AI to revise** it in natural language. AI applies a revision to the same project and regenerates the preview.

AI mode is an autonomous editing workflow, not a collection of suggestion buttons. No export is committed merely because an AI plan was generated. The preview is the approval gate. Manual editing must be able to take over the AI-created project without conversion or loss of editability.

Offline is the default and required operating mode for this workflow. Cloud services, if ever offered for a separate feature, must remain explicitly opt-in and must never be a silent fallback.

## Current implementation boundary (Alpha)

The current product path is more complete than the original architecture-only baseline: a user can submit a bounded offline editing brief from the active editor, selected local media is analyzed through currently verified signals, Granite generates a constrained structured plan, MOLI/MADAM gate execution, and the resulting canonical ProjectDocument is applied through the editor's revision-aware undo/save path. The editor then previews that same project, supports revision patches, and retains manual editing as a first-class workflow.

This baseline must not be confused with the broader specialist-AI vision in this document. The currently verified analysis signals are limited (scene-change sampling, spectral-flux beat/onset analysis, consent-gated smart-reframe analysis when available, and English-only Whisper tiny.en when ready). New intake models remain unavailable until their exact weights, licenses, sidecars, runtime contracts and delivery paths are verified. The code path is implemented; actual runtime, performance, thermal, playback, export and persistence acceptance remains unverified until the later test stage.
## 2. Alpha repository audit — what exists today

### Useful foundations already present

- **MOLI native C++20 core and JNI bridge:** `engine/core/`, `app/src/main/cpp/`, `MoliEngineBridge.kt`, and `MoliMediaOrchestrator.kt`. Native plan validation, worker registration/dispatch, cancellation, bounded job submission and progress reporting are present.
- **MOLI Android worker hosts:** Phase 1 (PIXEL, VOX, VISION), Phase 2 (TRACK, FLOW, UPSCALE), and Phase 3 (CHROMA, DENOISE) bridge selected native tools to existing Android engines.
- **MOLI media tools:** LENS probes staged media; ORBIT validates ranges/builds OTIO; FORGE validates an already-rendered output. These are useful building blocks, but the documented editor path still uses ORBIT as preflight and the richer Kotlin OTIO exporter as the authoritative export. FORGE does not render.
- **MADAM:** owns native memory admission/governance, Android memory budgets, trim policies, cache policies, telemetry and optional Granite TTM-R2 forecasting. Its README correctly makes forecasts advisory; live OS measurements and deterministic admission remain authoritative.
- **Editing and render foundation:** `ProjectDocument`, project persistence/autosave, timeline import/export, composition planning, shared `CompositionBuilder`, preview composition/player, FFmpeg/Media3 export, output verification, and export recovery components exist.
- **Specialist feature engines:** Whisper tiny.en, segmentation, reframe, stabilization/tracking, RIFE, Real-ESRGAN, inpainting, audio processing, silence detection, beat detection, subtitles and TTS-related components exist.
- **Auto-edit foundation:** `AutoEditPlanner` selects from already-scored source windows and supports source-order, highlight and beat-sync planning. It is a deterministic planner, not a complete media-understanding or autonomous-editing system.
- **Privacy routing:** the local-first AI router and consent-gated hybrid router exist. The local router selects a provider by purpose; the current generic byte-payload contract is not yet the typed multimodal/edit-plan contract needed for autonomous editing.

### Gaps that prevent the requested end-to-end experience

1. **No single end-to-end AI edit orchestrator is established.** The repository has many feature engines and MOLI workers, but the audit did not find a single workflow that turns a natural-language brief plus a media set into analysis, an editorial plan, a canonical project revision, preview validation and iterative revision.
2. **AutoEditPlanner starts too late in the pipeline.** It expects pre-scored `AutoEditWindow` inputs. It does not itself inspect clips, detect scenes, identify semantic content, transcribe audio, score story value, create the complete edit brief or commit a project.
3. **MOLI tool coverage is not equivalent to full AI-edit coverage.** Existing workers expose useful operations, but ORBIT is not yet the authoritative canonical timeline commit path. Some tools return analysis/descriptors and rely on Kotlin callers to apply undoable project edits. LENS is a probe, and FORGE is a validator—not a full decode/encode renderer.
4. **New model files are catalogued but not wired into app delivery/runtime.** The current `prepareBundledModelAssets` Gradle task copies Whisper tiny.en, SAM2, SelfieSegmenter, TTS and MADAM Granite TTM assets. It does not include the newly catalogued EfficientDet-Lite0, Pose Landmarker Lite, YAMNet, Silero VAD, SigLIP2, multilingual Whisper pair or Granite 3.3 2B GGUF. Their presence under `Models/` does not make them loadable or usable in the APK/AAB.
5. **New model runtime adapters and readiness contracts are missing or not demonstrated by the inspected integration.** Each model needs provenance, license approval, file/sidecar completeness, checksums, runtime compatibility, typed input/output contracts, resource estimates, model readiness and tests before activation.
6. **Granite identities must stay separate.** Granite TTM-R2 under MADAM is a memory-forecast model. Granite 3.3 2B Instruct is the intended language/reasoning model for editing intent and structured edit plans. They must not share registry IDs, paths, runtime adapters or responsibilities.
7. **No verified feedback-to-revision loop is demonstrated.** A user instruction such as “make the opening faster” must become a constrained patch against the current project revision—not a new unrelated edit or a destructive re-render of the source.
8. **Preview/export equivalence needs a hard contract.** The AI-created project must be previewed using the same timeline/composition semantics that export uses. Preview must not be a separate approximate edit that differs from the exported file.
9. **Model packaging is not yet an installable model-pack system.** The current Gradle asset-copy task and `BundledModelAssets` installer are APK asset extraction, not Play Asset Delivery. Large model delivery needs a separate, resumable, checksum-verified delivery design and storage lifecycle.
10. **Device acceptance remains essential.** Registration and source files alone do not prove that a model loads, fits memory, runs at useful speed, survives thermal pressure, or produces a correct rendered result on supported devices.

## 3. Target architecture and ownership

The dependency direction must be explicit. No model or LLM may mutate project state or invoke arbitrary system commands directly.

| Layer | Owner | Responsibility |
|---|---|---|
| User experience | Director X UI | Manual/AI mode selection, editing brief, progress, preview, approve/export, revision chat, manual takeover |
| Creative reasoning | Granite 3.3 2B Instruct | Interpret brief, ask for missing constraints only when necessary, rank editorial options, create/revise a typed edit plan, explain decisions |
| Workflow orchestration | AI Edit Orchestrator (new) | Own the analysis → plan → apply → preview → revise state machine; call model services and MOLI; persist checkpoints |
| Resource management | MADAM | Admit workloads, estimate memory, select model tiers, serialize/limit concurrency, load/unload models, manage caches, react to RAM/thermal/battery conditions |
| Deterministic execution | MOLI C++20 | Validate typed plans and allowlisted operations, schedule workers, enforce input/output schemas, cancellation, progress, job state and safe execution |
| Specialist inference | Typed model adapters (new/extended) | Vision, semantic retrieval, pose, speech, VAD, audio events, segmentation, enhancement and other focused inference |
| Timeline/project authority | Canonical ProjectDocument + transaction layer | Apply edits atomically, preserve stable IDs, undo/redo, autosave, revision history and manual-edit compatibility |
| Media rendering | Shared preview/composition + FFmpeg/Media3 pipeline | Decode, effects, audio mix, encode, mux and produce preview/export artifacts |
| Verification | Project/preview/export validators | Check timeline bounds, media availability, A/V sync, duration, frame geometry, audio peaks, decode/encode integrity and artifact integrity |

### Required rule

**Granite decides what should be done; MOLI decides whether the requested operations are valid and executes only registered tools; MADAM decides whether and when the workload can safely run; the canonical project transaction layer owns edits; FFmpeg/Media3 performs media processing.**

Granite must never emit executable shell/FFmpeg commands for direct execution. It emits a versioned structured edit-plan schema. MOLI validates each operation against registered schemas, capability availability and resource admission. Any unsupported or unsafe operation is rejected or explicitly degraded—not silently claimed as complete.

## 4. Model-to-tool integration map

| Model/tool | Intended role in AI editing | Integration requirement |
|---|---|---|
| Granite 3.3 2B Instruct GGUF | Natural-language brief, editorial reasoning, shot selection policy, plan/revision generation | Add a local GGUF runtime/provider (e.g. a validated llama.cpp integration), tokenizer/config validation, constrained JSON/schema output, cancellation and MADAM resource profile |
| Granite TTM-R2 | MADAM memory trend forecast only | Keep advisory; never use as creative editor or as sole admission authority |
| SigLIP2 W8A16 | Text-to-frame/image semantic embeddings and media retrieval | Inspect archive contents; identify image/text encoders, tokenizer, processor/config and quantization contract; implement embedding adapter and indexed search |
| EfficientDet-Lite0 INT8 | Object/scene cues and candidate frame metadata | TFLite adapter, labels/pre/post-processing contract, sampled-frame policy and detection confidence |
| Pose Landmarker Lite | Human pose, movement and action cues | MediaPipe Tasks adapter, task asset verification, frame sampling and landmark-to-feature contract |
| Whisper multilingual Tiny encoder + decoder | Offline multilingual transcription and timestamped dialogue | Verify decoder dependencies/tokenizer/vocabulary/config; add multilingual engine or extend Whisper runtime; do not assume tiny.en adapter can load it |
| Silero VAD | Speech activity regions, silence boundaries and speech-aware cuts | ONNX adapter, sample-rate/channel contract, timestamps and confidence; coordinate with Whisper rather than replacing transcription |
| YAMNet | Audio-event classification (music, environmental sounds, events) | TFLite adapter, labels and input window contract; do not treat it as ASR, beat detection or music source |
| Existing beat/onset DSP | Beat/tempo and cut alignment | Keep deterministic DSP separate from YAMNet classification |
| SAM2 / SelfieSegmenter / MODNet | Subject masks, background removal and selective effects | Use only after model/license/runtime gates; choose model by task and device budget |
| RIFE / Real-ESRGAN / LaMa / Udnie | Optional interpolation, upscale, inpainting and style effects | Invoke only when requested or editorially justified; validate licenses and model readiness |
| DeepFilterNet / RNNoise / audio DSP | Speech/noise cleanup, gain, loudness and mixing | Typed audio workers; preserve source audio and expose reversible effects |
| Piper / Kokoro | Offline generated voiceover where requested | Keep optional; verify voice/model licenses and language/voice readiness |

YAMNet does not replace beat detection. Silero VAD does not transcribe speech. EfficientDet and pose are evidence providers, not editorial decision-makers. Model selection is task-driven; never load the entire inventory simultaneously.

## 5. Canonical autonomous AI-edit workflow

1. **Create an AI edit session.** Capture the natural-language brief, selected media IDs, target duration, aspect ratio, resolution, frame rate, language, intended platform/style, music/voice preferences and content constraints. Persist an immutable session ID and source-project revision.
2. **Inspect media.** MOLI/LENS and the Android media-ingest layer collect duration, stream metadata, orientation, frame rate, audio layout, source fingerprints and decode health. Generate bounded proxies/thumbnails where useful.
3. **Build an analysis index.** Sample frames adaptively; detect scene boundaries; run relevant object/pose/segmentation/semantic models; extract audio; run VAD and Whisper; classify sound events with YAMNet; run beat/onset DSP separately. Cache results by source fingerprint, model version and analysis settings.
4. **Build editorial evidence.** Derive candidate windows with source time ranges, quality, semantic relevance, speech/dialogue, subject presence, motion, audio quality, repetition and confidence. Keep provenance for every score and never invent content not found in source media.
5. **Create a narrative/edit plan.** Granite interprets the user brief and analysis evidence and emits a versioned, typed plan: story beats, selected source ranges, order, pacing, transitions, framing, audio, subtitles, effects and export target. Ask the user one focused question only if a required creative constraint cannot be reasonably inferred.
6. **Validate and resource-plan.** MADAM estimates peak memory and thermal impact, selects the smallest suitable model tier, determines safe concurrency and cache budgets. MOLI validates plan schema, source fingerprints, allowed operations, timeline ranges, dependencies and capability readiness. Reject invalid steps before project mutation.
7. **Apply transactionally.** MOLI dispatches registered tools; the project transaction layer translates validated outputs into canonical ProjectDocument/timeline operations. Every change is reversible, undoable and associated with the AI session/revision. Do not overwrite original source media.
8. **Build and validate preview.** Use the same composition graph and timing rules as export. Render a review-quality preview (proxy/low-resolution or bounded segments if necessary), verify audio/video sync, duration, black/frozen frames, missing media, invalid transitions and output readability. Keep the project editable.
9. **Ask for approval.** Show the playable preview, timeline, summary of key decisions, warnings and resource status. Present **Export** and **Ask AI to revise** as distinct actions. No automatic final export.
10. **Revise in place.** Interpret feedback against the current project revision, produce a minimal patch, validate it, apply it transactionally, rebuild the affected preview regions and re-run checks. Preserve prior revisions and support undo.
11. **Export on user approval.** The normal export service renders the approved canonical project; run output verification and MOLI/FORGE post-validation. Publish atomically and retain project linkage.
12. **Manual takeover.** Open the same AI-generated ProjectDocument in the normal editor. Manual changes become the new revision; AI can be invoked again against that revision if the user chooses.

## 6. New integration contracts to implement

Create explicit, versioned contracts rather than passing arbitrary JSON/byte arrays between unrelated subsystems:

- `AiEditRequest`: user brief, source asset IDs/fingerprints, output constraints, preferences and privacy mode.
- `MediaAnalysisManifest`: source fingerprints, scene windows, frame/audio analysis, transcripts, embeddings, confidence, model versions and cache keys.
- `AiEditPlan`: ordered typed operations and timeline intent, source ranges, effects, audio/caption actions, dependencies, expected outputs and explanation metadata.
- `AiEditPatch`: revision ID, base project revision, minimal operations, preconditions and rollback information.
- `ToolCapabilityDescriptor`: input/output schema versions, required models, runtime/ABI, estimated memory, thermal cost, cancellation support and availability reason.
- `AiEditSessionState`: queued, ingesting, analysing, planning, waiting_for_resources, applying, preview_rendering, preview_ready, revision_pending, exporting, completed, cancelled or failed.
- `PreviewValidationReport`: decode status, A/V sync, timeline coverage, duration, geometry, audio health, missing assets and warnings.

Every plan and patch must include a schema version, source fingerprint, base project revision and deterministic IDs. A plan generated for an old project revision must not apply to a newer revision without rebasing and revalidation.

## 7. Implementation phases and exit gates

### Phase 0 — Freeze contracts and verify current baseline
- Document current ProjectDocument/timeline mutation APIs, undo/redo, preview/export graph, MOLI tool schemas and MADAM admission API.
- Map every existing model/engine to a capability ID and identify duplicate or orphan execution paths.
- Add a model manifest with provenance, license, checksum, runtime, sidecars, memory estimate, supported ABI and readiness state.
- **Exit:** architecture review complete; no model is marked active solely because its file exists.

### Phase 1 — Model registry and delivery
- Extend model registry/readiness with all eight newly catalogued files and existing approved assets.
- Inspect SigLIP2 archive and Whisper multilingual dependencies before declaring them ready.
- Add verified adapters for EfficientDet, Pose, Silero VAD, YAMNet, SigLIP2, multilingual Whisper and Granite 3.3 2B.
- Integrate a checksum-verified, resumable model-pack delivery strategy. Keep small essential assets bundled only when justified; use Play Asset Delivery/on-demand delivery for large optional models where appropriate. Keep a documented sideload path.
- **Exit:** each model has load/inference contract tests, checksum/license gates and device memory/runtime measurements; unavailable models degrade explicitly.

### Phase 2 — Unified MADAM capability scheduling
- Define one capability registry consumed by UI, AI orchestrator and MOLI.
- Connect model load/unload, memory reservations, cache budgets, concurrency, thermal and battery policy to MADAM.
- Ensure every MOLI worker declares model dependencies and resource estimates before admission.
- **Exit:** stress tests show bounded memory, cancellation, unload/reload and deterministic fallback without app crashes or unsafe admission.

### Phase 3 — Typed MOLI editing tools and canonical project transactions
- Register typed tools for media ingest/probe, scene sampling, embeddings, object/pose analysis, VAD, ASR, sound classification, beat analysis, candidate scoring, timeline operations, caption placement, audio mix and preview rendering.
- Promote ORBIT from preflight-only use into a validated timeline import/preview/commit path, or explicitly define a canonical Kotlin transaction adapter with equivalent validation. There must be one authoritative project mutation path.
- Add reversible project operations for trims, splits, reorder, transitions, titles, captions, crop/reframe, audio gain/ducking and optional effects.
- **Exit:** a synthetic plan can be validated, applied, undone, redone, saved, reopened and previewed with identical timeline semantics.

### Phase 4 — Autonomous AI editing MVP
- Implement AI edit session state machine and Granite provider with constrained structured output.
- Implement the first end-to-end workflow: import several clips → analyse scenes/audio → select highlights → arrange story → add basic transitions and optional captions/music → create editable timeline → render preview.
- Keep effects conservative and optional. Do not require every model for the MVP.
- **Exit:** offline on supported devices, a user brief reliably creates an editable project and a playable preview; user can export or request a revision.

### Phase 5 — Revision loop and manual takeover
- Implement revision prompts as minimal `AiEditPatch` operations against the current revision.
- Preserve project history, AI reasoning summary, undo/redo and user edits.
- Allow seamless manual editing after AI preview and re-entry into AI mode.
- **Exit:** repeated feedback does not reset the project, lose manual edits, duplicate clips or desynchronise timeline/preview.

### Phase 6 — Advanced specialist workflows
- Add semantic search, multilingual subtitles, speech-aware edits, sound-event-aware cuts, pose/action cues, smart reframe, subject masks, audio cleanup, beat matching and optional enhancement models.
- Each capability is independently gated and can be skipped when unsupported or unnecessary.
- **Exit:** feature-specific quality, performance, licensing and device acceptance pass.

### Phase 7 — Release readiness
- Run CI/unit/instrumentation tests, native tests, model contract tests, low-memory/thermal tests, cancellation/recovery tests, preview/export parity tests and device matrix acceptance.
- Verify offline operation with network disabled after model installation.
- Verify model delivery, storage cleanup, upgrade migration and integrity recovery.
- **Exit:** no critical crash, timeline corruption, silent model fallback, preview/export mismatch or unverified model activation.

## 8. Required acceptance scenarios

1. **Basic autonomous edit:** user selects 3–10 mixed clips and asks for a 30-second cinematic montage. App analyses footage offline, creates a timeline, renders a preview and offers Export/Revise.
2. **Revision:** user says “make the opening faster and keep the beach scene longer.” Only affected timeline ranges change; unrelated edits remain intact.
3. **Manual takeover:** user opens the AI result manually, moves a clip, adds a title, saves, closes and reopens without losing the AI project.
4. **Speech-aware edit:** multilingual speech is transcribed; VAD boundaries and Whisper timestamps are respected; captions match dialogue. Timing-only fallback must never be presented as a transcript.
5. **Audio-aware edit:** YAMNet identifies sound events; separate DSP finds beats; the plan uses each signal for its proper purpose.
6. **Missing model:** absent/corrupt/unlicensed/unavailable model is reported clearly; the app uses an approved fallback or skips the capability.
7. **Low-memory/thermal device:** MADAM reduces concurrency, unloads optional models or selects a lighter route; the workflow remains cancellable and does not exceed admission limits.
8. **Preview/export parity:** approved preview and final export have the same clip order, cuts, transitions, crop, captions, audio timing and duration within defined render tolerances.
9. **Failure recovery:** app process death during analysis, plan application or preview render recovers from a checkpoint without corrupting the canonical project.
10. **Offline guarantee:** after required models are installed, airplane mode does not block autonomous editing, preview, revision or export.

## 9. Non-negotiable engineering safeguards

- Never let the LLM execute arbitrary shell commands, FFmpeg strings, filesystem paths or unrestricted JNI calls.
- Validate every source range, output range, URI, model state, resource estimate and operation against typed schemas and allowlists.
- Keep original media immutable; use app-private staged outputs and atomic publication.
- Make project mutation transactional, revisioned, undoable and crash-recoverable.
- Share canonical timeline/composition semantics between manual editing, AI preview and final export.
- Treat model output as untrusted/uncertain evidence; include confidence and provenance, and allow user correction.
- No silent cloud fallback; offline-first behavior is explicit and testable.
- Do not ship models until redistribution terms and model-weight licenses are reviewed independently from runtime-library licenses.

## 10. Immediate next engineering sequence

1. Implement the typed capability/model manifest and audit each asset's actual runtime/sidecar/license readiness.
2. Connect MADAM admission to every MOLI worker and expose reliable availability/resource estimates.
3. Establish the single canonical ProjectDocument transaction interface for MOLI timeline operations and AI revisions.
4. Add Granite 3.3 2B local inference and the typed AI edit request/plan/patch contracts.
5. Implement analysis indexing and candidate-window generation, then connect the existing AutoEditPlanner as one planner component—not the whole AI editor.
6. Build the preview-first autonomous editing session and revision UI.
7. Add specialist models incrementally and gate each with device acceptance.

**Definition of done:** a user can choose AI Editing, describe the desired video, leave Director X to perform the complete offline edit, watch the generated preview, request changes repeatedly, then export—or switch to Manual Editing at any point—without losing the same editable project.
