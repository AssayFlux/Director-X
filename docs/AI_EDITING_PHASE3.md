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

The current preview validator probes the beginning, middle and final in-range source positions for each video clip. This is stronger structural evidence than a single-frame probe but does not prove continuous playback across the full timeline. Audio decode and timeline timing checks do not prove measured A/V synchronization. Source-level validation does not establish device decoder stability, long-form playback, thermal behavior or parity between preview and final export.

## Remaining engineering

1. Make project application, persistence and preview state transitions recoverable as one user-visible transaction. A failed save or preview must not leave ambiguous partially-applied state.
2. Ensure cancellation propagates through media analysis, plan execution, project application and preview preparation, and that native work is drained before resources are released.
3. Keep preview composition and export composition derived from the same canonical timeline semantics.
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
