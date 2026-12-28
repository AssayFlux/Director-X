# Director X — Three-Phase Offline AI Editing Implementation

**Target:** Alpha only. No feature branches or pull requests.  
**CI policy during engineering:** `Director X | Code Quality` is `workflow_dispatch`-only. Do not dispatch it until Phase 3 engineering is complete and the verification stage is explicitly started. No push/PR quality run is enabled during this pass; QA APK packaging remains manually dispatchable.

## Product identity — SABNAM

**SABNAM** is the collective product name for all AI-driven editing work in Director X. It covers the complete three-phase offline workflow; Granite, MOLI, MADAM and specialist models retain their component identities. See [SABNAM architecture](SABNAM.md).

## Product outcome

Manual Editing remains complete. AI Editing is an autonomous offline workflow: the user describes the result, Director X analyses the selected media, makes the edit, creates an editable timeline and renders a playable preview. The user chooses Export or requests natural-language revisions. The same project remains available for manual takeover.

## Phase 1 — Integration foundation

- Establish versioned AI edit request, source asset, output, plan, typed operation, revision patch, session state, capability and preview-validation contracts.
- Validate local media URI schemes (including provider/path structure and file-path traversal rejection), source fingerprints, source ranges, operation allowlists and project revision preconditions.
- Add a deterministic SHA-256 source-set fingerprint, stable across asset ordering and sensitive to URI, type, duration and source fingerprint changes.
- Add a last-mile validation gate that returns typed validated-plan/validated-patch tokens only after request, source-set, operation and current-revision checks pass. Revision patches reuse the complete first-pass operation validator.
- Add the Phase 1 execution boundary: re-read the authoritative project/source snapshot, acquire MADAM's resource lease, re-check revision after admission, and pass only a validated token to MOLI's atomic mutation port. Reject unchanged/blank commit revisions and report lease-cleanup failures without falsely converting an already-committed edit into a failed edit. The MOLI implementation must enforce the expected revision inside its transaction.
- Keep plans declarative: no LLM-generated shell commands, arbitrary FFmpeg strings, filesystem paths or direct project mutation.
- Keep MADAM resource descriptors advisory; live measurements and native deterministic MOLI admission remain authoritative. The Granite worker now declares a 2,200 MiB peak estimate to MOLI before llama.cpp is invoked. Every Android-hosted worker has an explicit per-codename estimate; an unrecognized Android host codename now declares zero, which the native engine rejects before execution rather than silently applying a generic memory budget.
- Preserve AutoEditPlanner as a deterministic selection component, not the complete AI editor.
- Add contract tests for malformed requests and unsafe local URIs, stale revisions, invalid source ranges, audio/video type mismatches, source fingerprint drift, patch validation, MADAM denial/races, MOLI failure, lease cleanup and preview approval eligibility.
- Disable automatic QA APK pushes during this build effort; keep manual workflow dispatch available.

**Implementation status:** the versioned contracts, source fingerprinting, strict URI/range/operation validation, validated-plan tokens and standalone MADAM/MOLI execution-gate contract are implemented. The live application path now rechecks the active editor revision before inference, rechecks it again before applying the result, validates the compiled ProjectDocument, commits through the editor state boundary, rebuilds playback, records undo history and invokes the existing save/autosave path. Granite inference and every activated analysis worker are dispatched through native MOLI admission backed by MADAM's live memory governor. The production commit boundary is intentionally editor-owned: `EditorViewModel` rechecks the authoritative project revision immediately before one atomic `StateFlow` update that applies the canonical document and appends the undo snapshot together; it then drains preview rebuild and journal-backed persistence under `NonCancellable`. Project journal/autosave file publications, backup rotations, rollback and journal deletion now fsync their parent directories after directory-entry changes; recovery-copy and managed-media reference scans explicitly preserve coroutine cancellation. These are source-level durability/cancellation hardenings, not a substitute for the deferred process-death fault-injection and device verification. `AiEditExecutionGate` remains a separately testable contract seam rather than a second production mutation path; its validation/admission rules must not be mistaken for an additional live lease. Native MOLI/MADAM admission covers the expensive analysis and inference workers, while the final editor-state commit is bounded and serialized by the editor state owner.

**Engineering completion:** Phase 1 source integration and hardening are complete on Alpha. This is an engineering milestone only; no build, test, CI or physical-device pass is implied. The next stage is the separately controlled verification → failure-fix → retest cycle.

**Exit gate:** Code Quality must pass, including Android compilation and the Phase 1/2 regression suite. Physical-device testing must still confirm persistence durability, undo/redo and autosave recovery under real media workloads.

## Phase 2 — Autonomous analysis and edit execution

**Implemented on Alpha (end-to-end integration path):**
- Compile the vendored llama.cpp CPU runtime into the native MOLI library and provide a JNI-backed Granite 3.3 2B model lifecycle.
- Import the pinned GGUF locally into app-private storage with a bounded size ceiling, upstream SHA-256 verification, free-storage preflight and staged replacement. The Alpha Git LFS payload has been replaced with the exact IBM publisher artifact from immutable revision `5696108c96089f29893129f14ab5b1c66c32f3e2`; SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852` and exact size 1,545,303,328 bytes were verified by the isolated repair workflow and by reading the Alpha pointer back. Import/runtime/device acceptance remains a separate gate. Do not silently embed the 1.545 GB model in the base APK/AAB.
- Register `GRANITE_EDIT` as an Android-hosted MOLI worker with a 2,200 MiB native memory-admission estimate and a strict prompt/max-token schema.
- Register bounded `SCENE` and `BEAT` analysis workers with MADAM memory estimates; route them, `VISION` and `VOX` through native MOLI dispatch so each activated analysis call passes native memory admission.
- Analyze source metadata, bounded low-resolution scene-change samples, consent-gated MediaPipe smart-reframe windows, verified Whisper tiny multilingual speech segments, Silero VAD speech-activity intervals and spectral-flux beat/onset DSP. Analysis is bounded to 24 source assets and compact evidence to keep local inference within the prompt budget.
- Build a bounded Granite prompt from the user's brief, output constraints, asset IDs and verified analysis evidence; do not pass filesystem paths or raw media URIs to the model.
- Strictly decode Granite JSON into Phase 1 typed operations and reject unknown operations, malformed values, invalid ranges, stale revisions and invalid transition adjacency/duration.
- Compile validated operations into the canonical editable `ProjectDocument` with clip placement, captions, transitions, audio gain, speed/reverse, allowlisted effects and geometric transforms. Recompute overlap and transition adjacency from speed-adjusted durations. Preserve the source media-bin manifest and existing document metadata while replacing the AI-generated timeline.
- Expose AI Editing in the editor alongside the deterministic highlight scorer: import the verified local GGUF, enter an editing brief, choose 16:9/9:16/1:1, generate a plan and inspect its summary/warnings.
- Build requests from the active editor timeline with stable source identities; reject stale project revisions before and after inference and again at application.
- Apply the compiled document through the live EditorViewModel mutation path, record undo history, rebuild playback and save through the existing project persistence path. Manual editing remains available on the same canonical timeline.
- Add native-worker integration checks, scene-change tests, compiler metadata-preservation tests and bounded-analysis contracts.
- Return live model-capability metadata with each analysis result: native registration, verified runtime readiness, consent/model gates, and an explicit blocked reason for SigLIP2. Multilingual Whisper now has a pinned offline encoder/decoder/tokenizer bundle and explicit-language VOX dispatch; report it unavailable until the bundled files are installed and verified. Do not advertise unavailable status for active specialist vision adapters.

**Still gated (not claimed as integrated):**
- The live editor transaction is now wired. Device-level acceptance is still required for transaction durability, playback rebuild, undo/redo, and autosave recovery under real media workloads.
- Multilingual Whisper is now the VOX transcription path: the encoder, decoder and tokenizer are included in the offline Android asset bundle; the Gradle asset-preparation task fetches the tokenizer from one immutable upstream revision and verifies its pinned size/SHA-256. The runtime verifies the installed files, and the decoder receives validated language/task tokens and timestamp token offsets. No runtime model download is required. CI and multilingual device-quality verification remain open.
- Silero VAD's pinned ONNX adapter is now implemented on Alpha: checksum-verified bundled install, 16 kHz 512-sample frames plus 64-sample context, recurrent `[2,1,128]` state, bounded five-minute audio decode, hysteresis-based speech intervals, MOLI native registration/admission, MADAM session release and AI-edit evidence integration. YAMNet also has an Alpha TFLite adapter: checksum-verified bundled model and class-map installation, dynamic waveform tensor resizing, 521-class output validation, 16 kHz 0.975-second windows with 0.48-second hop, native MOLI registration/admission, MADAM session release and compact AI-edit evidence. Both adapters still require CI and device verification. EfficientDet-Lite0 and Pose Landmarker Lite now have Alpha MediaPipe adapters with pinned checksum-verified bundled models, bounded 24-frame sampling, native MOLI registration/admission, MADAM release, consent-version-2 gating and compact AI-edit object/pose evidence. CI and device verification remain pending. SigLIP2 remains gated until its QNN runtime compatibility and target-device acceptance are complete.
- Spectral-flux beat/onset timing is connected with a five-minute source limit. YAMNet scores are not calibrated probabilities and must remain advisory until task-specific calibration; full scene-boundary/semantic retrieval analysis remains gated.
- The native JSON grammar and strict typed decoder are implemented; Granite chat-template conformance, grammar behavior on the shipped GGUF, on-device latency, thermal and memory acceptance remain required.
- MADAM now schedules serialized Granite unloads on background/critical memory pressure; physical-device race, reload and memory-reclamation acceptance remains required.

**Exit gate:** Code Quality passes Android compilation, unit tests and native contracts; a supported physical device successfully imports/loads Granite, runs the bounded analysis workers under MADAM admission, generates a valid plan, applies the canonical document, and survives save/reopen/undo. The code path is implemented, but CI and physical-device acceptance are still pending.

**Phase 2 source-engineering status: COMPLETE on Alpha.** The analysis, Granite inference, strict operation decoding, canonical document compilation and editor application path are integrated. This does not imply CI, build, test, emulator or physical-device acceptance. Runtime/model qualification and gated SigLIP2 activation remain deferred to the final verification stage.

## Phase 3 — Preview, revision, approval and manual handoff

- Build preview using the same composition and timing semantics as final export.
- Validate decode, A/V sync, duration, timeline coverage, missing assets and preview integrity.
- Present the playable preview with explicit Export and Ask AI to revise actions.
- Convert feedback into minimal revision patches against the latest project revision; preserve history and reject stale patches.
- Rebuild affected preview regions and rerun validation.
- Open the AI-generated ProjectDocument in Manual Editing with clips, tracks, effects, captions and undo history intact.
- Permit AI re-entry after manual edits against the newest revision.

**Implementation status on Alpha — source engineering complete:**
- The applied AI ProjectDocument is previewed by the editor's existing CompositionPlayer path; preview and export consume the same canonical timeline/composition semantics.
- AiEditPreviewValidator performs five bounded, evenly distributed video-frame probes per clip, verifies decoded audio PCM output, timeline coverage, clip timing and duration. It returns stable machine-readable categories for missing video/assets, decode failures, zero duration, timeline gaps and invalid clip timing.
- Natural-language revision feedback is reduced to a minimal, bounded, revision-bound AiEditDocumentPatch; project identity, schema, base revision and conflicting IDs are validated before apply.
- The preview panel exposes play, revise, approve/export and Manual Editing actions. Approval is tied to the exact current project fingerprint and validation result; stale previews cannot be approved.
- AI changes use the undoable editor commit and journal-backed persistence path. Preview readiness is withheld after a failed rebuild or persistence outcome without discarding the user's editable timeline. Media3 graph builds are serialized and interactive validation is cancellation-aware.
- Revision history is preserved through the editor undo stack. AI can be re-entered against the current revision after manual edits.
- The app is portrait-locked by default, with a persisted default-on Portrait lock preference in Editing settings and a shared in-editor quick control to unlock landscape.

**Phase 3 source-engineering status: COMPLETE on Alpha.** This does not imply CI, build, test, emulator or physical-device acceptance.

**Remaining verification gates:** continuous playback, measured A/V sync, seek/scrub, preview/export parity, long-form revision/recovery, memory-pressure and thermal acceptance on supported physical devices. Five-point video probes and bounded audio decode are structural preflight checks, not full-playback proof.

**Exit gate:** Code Quality and supported-device acceptance must pass for release readiness.

## Editor layout acceptance items carried forward

These user-reported issues remain open for the next verification cycle and must not be marked fixed from source-only geometry changes:

- More panel first-open blank bottom area and first-frame expansion/layout settling.
- Excess top-bar spacing: distinguish duplicate/hardcoded padding from required Android status-bar and display-cutout insets; preserve safe drawing protection.
- Timeline vertical resize must resize the actual preview video surface, not only its parent. The largest possible project-aspect-ratio frame must fit the available preview pane without crop/stretch and be centred on both axes.
- Validate the minimum-preview-height clamp, compact windows, rotation, font scaling and immersive mode.

## Build discipline

- Commit directly to Alpha. Never create a branch or pull request for this implementation.
- Keep Code Quality `workflow_dispatch`-only throughout the engineering pass; do not dispatch it during implementation. After Phase 3 engineering is complete, restore the agreed verification triggers and begin the separate test → fix → retest stage.
- Do not report tests as passing until the Code Quality workflow reports success.
- Keep commits small, reviewable and independently buildable. Do not activate unverified model assets.
