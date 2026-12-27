# Director X — Three-Phase Offline AI Editing Implementation

**Target:** Alpha only. No feature branches or pull requests.  
**Automatic CI policy:** only `Director X | Code Quality` runs on implementation pushes. QA APK packaging remains manually dispatchable.

## Product outcome

Manual Editing remains complete. AI Editing is an autonomous offline workflow: the user describes the result, Director X analyses the selected media, makes the edit, creates an editable timeline and renders a playable preview. The user chooses Export or requests natural-language revisions. The same project remains available for manual takeover.

## Phase 1 — Integration foundation

- Establish versioned AI edit request, source asset, output, plan, typed operation, revision patch, session state, capability and preview-validation contracts.
- Validate local media URI schemes (including provider/path structure and file-path traversal rejection), source fingerprints, source ranges, operation allowlists and project revision preconditions.
- Add a deterministic SHA-256 source-set fingerprint, stable across asset ordering and sensitive to URI, type, duration and source fingerprint changes.
- Add a last-mile validation gate that returns typed validated-plan/validated-patch tokens only after request, source-set, operation and current-revision checks pass. Revision patches reuse the complete first-pass operation validator.
- Add the Phase 1 execution boundary: re-read the authoritative project/source snapshot, acquire MADAM's resource lease, re-check revision after admission, and pass only a validated token to MOLI's atomic mutation port. Reject unchanged/blank commit revisions and report lease-cleanup failures without falsely converting an already-committed edit into a failed edit. The MOLI implementation must enforce the expected revision inside its transaction.
- Keep plans declarative: no LLM-generated shell commands, arbitrary FFmpeg strings, filesystem paths or direct project mutation.
- Keep MADAM resource descriptors advisory; live measurements and native deterministic MOLI admission remain authoritative. The Granite worker now declares a 2,200 MiB peak estimate to MOLI before llama.cpp is invoked.
- Preserve AutoEditPlanner as a deterministic selection component, not the complete AI editor.
- Add contract tests for malformed requests and unsafe local URIs, stale revisions, invalid source ranges, audio/video type mismatches, source fingerprint drift, patch validation, MADAM denial/races, MOLI failure, lease cleanup and preview approval eligibility.
- Disable automatic QA APK pushes during this build effort; keep manual workflow dispatch available.

**Exit gate:** contracts and execution-boundary tests compile and pass; invalid, stale, source-mismatched or resource-denied plans never reach the MOLI mutation port. The generic validated mutation boundary remains fail-closed. Phase 2 now connects Granite inference to MOLI native admission, but the production adapter that atomically persists a compiled ProjectDocument through the live editor store remains open.

**Phase 1 implementation checklist:** versioned offline-only request/output/asset contracts; typed allowlisted edit operations; source-set SHA-256 identity; stale project/source checks before and after resource admission; non-copyable validated plan/patch tokens; MADAM lease acquisition and guaranteed release; atomic MOLI mutation-port contract with expected-revision compare; and tests proving invalid, stale, source-changed, offline-disabled and resource-denied requests cannot reach mutation. The Granite inference path now uses MOLI's native memory admission and Android host dispatch. The live ProjectDocument store transaction, undo/redo and autosave adapter remains an explicit integration gate.

## Phase 2 — Autonomous analysis and edit execution

**Implemented on Alpha (integration scope):**
- Compile the vendored llama.cpp CPU runtime into the native MOLI library and add a JNI-backed Granite 3.3 2B model lifecycle.
- Import the pinned GGUF locally into app-private storage with exact byte-length and SHA-256 verification. Do not silently embed the 1.545 GB model in the base APK/AAB.
- Register `GRANITE_EDIT` as an Android-hosted MOLI worker with a 2,200 MiB native memory-admission estimate.
- Analyze video metadata, invoke the existing consent-gated MediaPipe reframe adapter when ready, invoke verified Whisper tiny.en transcription when ready, and run spectral-flux beat/onset DSP on sources up to five minutes.
- Build a bounded Granite prompt from the user's request, output constraints, asset IDs and verified analysis evidence; do not pass file paths or raw URIs to the model.
- Strictly decode Granite JSON into the Phase 1 typed operations and reject unknown operations, malformed values, invalid ranges, stale revisions and unsupported transitions.
- Compile validated operations into the canonical editable `ProjectDocument` with clips, captions, transitions and audio gain; reject overlapping same-track clips. `MoliMediaOrchestrator.createAiEditDocument(project, request)` exposes the one-call analysis → Granite plan → document path.
- Build AI requests from the active editor timeline with stable source identities; reject stale project revisions before and after inference.
- Commit compiled documents through the live EditorViewModel mutation path with undo/redo of both timeline and project output settings, preview timeline rebuild, and the existing project document/autosave coordinator.
- Add decoder/compiler regression tests and document the model provisioning and evidence boundaries.

**Still gated (not claimed as integrated):**
- The live editor transaction is now wired. Device-level acceptance is still required for transaction durability, playback rebuild, undo/redo, and autosave recovery under real media workloads.
- Whisper tiny.en is English-only. The multilingual Whisper intake pair is not connected.
- Silero VAD, YAMNet, EfficientDet-Lite0, Pose Landmarker Lite and SigLIP2 remain catalogue intake only until source provenance, exact weight licences, tensor/sidecar contracts, runtime compatibility and device tests are complete.
- Spectral-flux beat/onset timing is connected with a five-minute source limit. YAMNet audio-event classification and full scene-boundary/semantic retrieval analysis remain gated.
- Granite chat-template conformance, constrained JSON/grammar decoding, on-device latency, thermal and memory acceptance remain required.
- MADAM now schedules serialized Granite unloads on background/critical memory pressure; physical-device race, reload and memory-reclamation acceptance remains required.

**Exit gate:** supported-device native build and inference pass; the live editor persists the compiled ProjectDocument atomically with undo/autosave; all activated analysis signals have verified model/runtime/licence contracts; and offline request → analysis → Granite plan → editable timeline is reproducible.

## Phase 3 — Preview, revision, approval and manual handoff

- Build preview using the same composition and timing semantics as final export.
- Validate decode, A/V sync, duration, timeline coverage, missing assets and preview integrity.
- Present the playable preview with explicit Export and Ask AI to revise actions.
- Convert feedback into minimal revision patches against the latest project revision; preserve history and reject stale patches.
- Rebuild affected preview regions and rerun validation.
- Open the AI-generated ProjectDocument in Manual Editing with clips, tracks, effects, captions and undo history intact.
- Permit AI re-entry after manual edits against the newest revision.

**Exit gate:** offline request → analysis → edit → preview → repeated revision → approved export works, with manual takeover and preview/export parity.

## Build discipline

- Commit directly to Alpha. Never create a branch or pull request for this implementation.
- Only Code Quality should run automatically during implementation. Correct any unrelated automatic workflow trigger before proceeding.
- Do not report tests as passing until the Code Quality workflow reports success.
- Keep commits small, reviewable and independently buildable. Do not activate unverified model assets.
