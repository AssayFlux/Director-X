# Director X — Three-Phase Offline AI Editing Implementation

**Target:** Alpha only. No feature branches or pull requests.  
**Automatic CI policy:** only `Director X | Code Quality` runs on implementation pushes. QA APK packaging remains manually dispatchable.

## Product outcome

Manual Editing remains complete. AI Editing is an autonomous offline workflow: the user describes the result, Director X analyses the selected media, makes the edit, creates an editable timeline and renders a playable preview. The user chooses Export or requests natural-language revisions. The same project remains available for manual takeover.

## Phase 1 — Integration foundation (started)

- Establish versioned AI edit request, source asset, output, plan, typed operation, revision patch, session state, capability and preview-validation contracts.
- Validate local media URI schemes, source fingerprints, source ranges, operation allowlists and project revision preconditions.
- Keep plans declarative: no LLM-generated shell commands, arbitrary FFmpeg strings, filesystem paths or direct project mutation.
- Submit model/resource requirements to MADAM; live measurements and deterministic native admission remain authoritative.
- Preserve AutoEditPlanner as a deterministic selection component, not the complete AI editor.
- Add contract tests for malformed requests, stale revisions, invalid source ranges, audio/video type mismatches and preview approval eligibility.
- Disable automatic QA APK pushes during this build effort; keep manual workflow dispatch available.

**Exit gate:** contracts compile and tests pass; invalid or stale plans cannot reach project mutation.

## Phase 2 — Autonomous analysis and edit execution

- Add local Granite 3.3 2B inference with constrained structured output. Keep Granite TTM-R2 separate as MADAM's advisory memory forecaster.
- Build media analysis: metadata, scene boundaries, sampled frames, semantic embeddings, object/pose cues, multilingual Whisper, Silero VAD, YAMNet audio events and separate beat/onset DSP.
- Integrate model adapters only after verifying assets, sidecars, runtime compatibility, checksums, redistribution rights and device resource requirements.
- Extend MOLI with typed allowlisted analysis and editing tools; MADAM admits work, schedules models and controls concurrency/lifecycle.
- Apply plans through one canonical reversible ProjectDocument transaction path with undo/redo, autosave and revision history.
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
