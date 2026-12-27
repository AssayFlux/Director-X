# Phase 3 — AI Preview, Revision and Manual Takeover

**Branch:** Alpha  
**Status:** Source integration present; runtime acceptance remains open.

## Product behavior

The AI workflow must edit the same canonical project that the normal editor uses. It must not generate a detached preview-only representation. After a successful AI plan is validated and applied, the editor can preview the resulting project, ask for a revision against the current project revision, or take over manually. Export is never automatic; the user approves it through the existing export flow.

## Implemented source foundations

- AI plan application is bound to the source project revision.
- AI patches are validated against the current revision; stale patches are rejected.
- The canonical ProjectDocument remains the project authority.
- AI changes flow through undoable project updates and persistence integration.
- Preview validation checks media presence, clip timing, timeline coverage, duration and decode evidence.
- Preview generation is tied to the edited project; stale preview results are rejected.
- Manual editing remains available after AI application.
- Export remains a separate, explicit user action.

## Known validation limits

The preview validator probes the beginning, middle and final in-range source positions for each video clip and uses scaled frame extraction on supported Android versions to avoid full-resolution probe allocations. Its interactive path checks cancellation between clips/samples and during bounded audio decode. AI application waits for the current Media3 composition rebuild and persistence outcome; preview readiness is withheld if the composition rebuild fails. Media3 graph builds are serialized so superseded manual edits cannot accumulate multiple obsolete graphs. These are structural checks, not proof of continuous full-timeline playback or measured A/V synchronization. Source-level validation does not establish device decoder stability, long-form playback, thermal behavior or parity between preview and final export.

## Remaining engineering

1. Preserve explicit commit outcomes across apply → preview → persistence. Current behavior keeps a committed edit in the canonical in-memory project if preview or saving fails, with preview readiness withheld and save failure surfaced as dirty state; it does not discard the user's edit. A complete interrupted autosave .tmp is now considered before an older primary, and .bak/.tmp artifacts remain intact during read-only recovery. Room and autosave remain separate physical stores, but the coordinator now writes a full-document journal before either store changes, persists Room and autosave under one lock, and removes the journal only after both writes succeed. Recovery compares the journal, interrupted autosave temp and committed primary by revision timestamp, so a newer periodic snapshot wins over an older pending journal. A failed Room/autosave write leaves the journal intact. Monotonic timestamps are assigned when immutable snapshots are captured; stale or unchanged periodic passes do not trigger redundant/stale Room mirrors. Fault-injected process-death verification and device-level recovery acceptance remain open.
2. Audit cancellation propagation through every remaining Android-hosted and native worker. The Granite plan publication, AI preview validation, Media3 preview rebuild and direct NativeMediaBridge paths now preserve cancellation; the bridge waits for native work to finish before caller resources can be released.
3. Keep preview composition and export composition derived from the same canonical timeline semantics. Surface a recoverable warning and preserve the editable timeline if a preview rebuild fails.
4. Expand validation to cover full clip decode windows, audio continuity, timeline boundaries and missing assets without claiming that sparse frame sampling is full playback.
5. Add stable, actionable failure categories for stale revision, missing source, unsupported operation, resource denial, cancellation, decode failure and persistence failure.
6. Preserve revision history and undo semantics across repeated AI revisions and manual edits.

## Verification required after engineering

- Continuous preview playback on supported physical devices and all supported media classes.
- Measured A/V sync and seek/scrub acceptance.
- Preview/export parity for video, audio, transitions, captions and timing.
- Repeated AI revision, cancellation, app interruption, persistence recovery and manual takeover.
- Long-form project, memory-pressure and thermal acceptance.

No build, test, emulator or physical-device result is claimed by this document.
