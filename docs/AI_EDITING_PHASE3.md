# Phase 3 — AI Preview, Revision and Manual Takeover

**Branch:** Alpha  
**Source-engineering status: COMPLETE on Alpha.** Runtime/device acceptance remains open and is not implied by this closeout.

## Product identity

This preview/revision/manual-takeover work is Phase 3 of **SABNAM**, the collective name for all AI-driven editing in Director X. Component names such as Granite, MOLI and MADAM remain unchanged. See [SABNAM](SABNAM.md).

## Product behavior

AI editing mutates the same canonical project used by Manual Editing. The user can play the current composition, request a natural-language revision, approve the reviewed revision for the existing export flow, or continue editing manually. Export is never automatic. Manual edits remain available throughout the AI workflow and invalidate any preview approval tied to an older project revision.

## Completed source engineering

- The editor's CompositionPlayer previews the canonical ProjectDocument; export uses the same canonical timeline/composition semantics.
- Preview approval is bound to the exact project fingerprint/revision and validation result. A manual edit or newer revision invalidates stale approval.
- Preview validation checks source presence, five bounded video-frame probes distributed across each clip's in-range source duration, actual decoded audio PCM output, timeline coverage, clip timing and project duration. Scaled frame extraction is used on supported Android versions to bound allocations.
- Preview validation exposes stable machine-readable failure categories for no video, video decode, audio decode, missing assets, zero duration, timeline gaps and invalid clip timing. User-facing warning text remains separate from those categories.
- Interactive validation checks cancellation between clips and every source probe. AI apply waits for the latest Media3 composition rebuild and persistence outcome; a failed rebuild withholds preview readiness without discarding the committed editable timeline.
- Media3 graph construction is serialized so superseded manual edits cannot publish obsolete preview graphs.
- Natural-language revisions target the latest active project revision and compile to a minimal revision-bound AiEditDocumentPatch. Patch validation checks project identity, schema, base revision, duplicate/conflicting IDs and bounded patch sizes.
- AI patch application preserves untouched project metadata/entities and uses the existing undoable editor commit and journal-backed persistence path.
- The preview surface exposes play, revise, approve/export and Manual Editing handoff. Revision history uses the editor undo stack; AI can be re-entered against the newest revision after manual edits.
- App orientation is portrait-locked by default. A single persisted Portrait lock preference is exposed in Editing preferences and as an in-editor quick control; disabling it permits sensor-based portrait/landscape rotation.

## Deliberate validation boundary

Five-point frame probing and bounded audio decoding are structural preflight checks, not continuous full-timeline playback or measured A/V synchronization. The source code does not claim decoder stability, long-form playback, thermal behavior or preview/export parity without the separate device verification stage. The editable project remains available if preview validation or persistence reports a recoverable failure.

## Verification required after engineering

- Continuous preview playback across supported devices and media types.
- Measured A/V sync, seek/scrub and long-form timeline acceptance.
- Preview/export parity for video, audio, transitions, captions, speed/reverse and timing.
- Repeated AI revisions, cancellation, manual takeover, undo/redo, app interruption and process-death recovery.
- Memory-pressure, thermal and export handoff acceptance.

No build, test, emulator or physical-device result is claimed by this document.

## Editor layout acceptance carried into verification

- More panel must open without the reported blank bottom region or first-frame layout jump.
- Top-bar spacing must be audited against Android safe insets; remove unintended duplicate padding without allowing status-bar/cutout overlap.
- Timeline resizing must resize the actual video surface to the largest centred frame that fits the preview pane at the exact project aspect ratio, without stretch or crop.
- Verify compact/large windows, orientation, font scaling and minimum-height constraints on devices.

