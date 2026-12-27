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
- Keep MADAM resource descriptors advisory; its live measurements and native deterministic admission remain authoritative. The Phase 2 scheduler will connect descriptors to the actual reservation/admission path.
- Preserve AutoEditPlanner as a deterministic selection component, not the complete AI editor.
- Add contract tests for malformed requests and unsafe local URIs, stale revisions, invalid source ranges, audio/video type mismatches, source fingerprint drift, patch validation, MADAM denial/races, MOLI failure, lease cleanup and preview approval eligibility.
- Disable automatic QA APK pushes during this build effort; keep manual workflow dispatch available.

**Exit gate:** contracts and execution-boundary tests compile and pass; invalid, stale, source-mismatched or resource-denied plans never reach the MOLI mutation port. The runtime-specific MADAM and MOLI adapters remain Phase 2 work; the Phase 1 boundary is deliberately fail-closed.

**Phase 1 implementation checklist:** versioned offline-only request/output/asset contracts; typed allowlisted edit operations; source-set SHA-256 identity; stale project/source checks before and after resource admission; non-copyable validated plan/patch tokens; MADAM lease acquisition and guaranteed release; atomic MOLI mutation-port contract with expected-revision compare; and tests proving invalid, stale, source-changed, offline-disabled and resource-denied requests cannot reach mutation. The production adapters that bind these interfaces to the live ProjectDocument store, MADAM admission implementation and MOLI transaction API are intentionally Phase 2 integration work, not claimed as complete here.

## Phase 2 — Autonomous analysis and edit execution

- Add local Granite 3.3 2B inference with constrained structured output. Keep Granite TTM-R2 separate as MADAM's advisory memory forecaster.
- Build media analysis: metadata, scene boundaries, sampled frames, semantic embeddings, object/pose cues, multilingual Whisper, Silero VAD, YAMNet audio events and separate beat/onset DSP.
- Integrate model adapters only after verifying assets, sidecars, runtime compatibility, checksums, redistribution rights and target-device resource requirements.
- Extend MOLI with typed allowlisted analysis and editing tools; MADAM admits work, schedules models and controls concurrency/lifecycle.
- Apply validated plans through one canonical reversible ProjectDocument transaction path with undo/redo, autosave and revision history.
- Reuse AutoEditPlanner only after analysis has produced evidence windows.

**Exit gate:** offline analysis can create, save, reopen and reproduce an editable timeline on supported devices without modifying source media.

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
