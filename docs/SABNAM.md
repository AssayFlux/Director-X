# SABNAM — Director X collective AI editing system

**SABNAM** is the product name for the complete collection of AI-driven editing work in Director X. It is one umbrella identity across the AI editing experience, not a new model, a replacement for MOLI or MADAM, or a claim that every catalogue model is active.

## Meaning and scope

When a user asks Director X to edit media automatically or with AI assistance, that workflow is called **SABNAM**. SABNAM includes the full user-facing lifecycle:

1. Understand the user's editing brief and output constraints.
2. Inspect selected local media and gather bounded, verified analysis evidence.
3. Plan an edit with the locally provisioned Granite 3.3 2B model and constrained typed operations.
4. Compile and apply changes to the canonical editable ProjectDocument.
5. Prepare and validate the composition preview.
6. Accept natural-language revisions, preserve revision history and allow immediate manual editing/takeover.
7. Hand off to the existing export flow only after explicit user approval.

SABNAM is an offline-first product workflow. It must not silently export, execute model-generated shell commands, access arbitrary filesystem paths, or mutate the project outside the canonical revision-checked editor transaction.

## Existing component ownership remains unchanged

| Component | Responsibility inside SABNAM |
|---|---|
| Granite 3.3 2B Instruct | Interpret the brief and generate constrained structured edit-plan JSON; it does not mutate projects. |
| MOLI | Native C++20 orchestration, worker registration/dispatch, cancellation, progress and deterministic worker admission boundary. |
| MADAM | Live memory admission/governance, resource budgets, pressure response and model/session lifecycle. |
| Canonical ProjectDocument / EditorViewModel | Authoritative project state, revision checks, atomic editor mutation, undo/redo and persistence. |
| Media3 / FFmpeg | Composition playback, media processing and export using shared timeline semantics. |
| Specialist models and DSP | Produce bounded evidence only when the model, asset, consent, runtime and device gates permit it. |

Do not rename MOLI, MADAM, Granite, Whisper, Silero VAD, YAMNet, MediaPipe or other individual model/worker identities to SABNAM. They remain implementation components under the SABNAM product umbrella. The existing 22 MOLI catalogue identities retain their technical names and separate readiness states.

## Three engineering phases

- **Phase 1 — safe integration foundation:** versioned requests/patches, local-source identity and validation, typed operations, revision safety, resource admission, canonical mutation, undo and persistence.
- **Phase 2 — autonomous analysis and edit execution:** local media analysis, bounded evidence, Granite planning, strict decoding, ProjectDocument compilation and undoable application.
- **Phase 3 — preview, revision and manual takeover:** canonical composition preview, revision-bound approval and patches, stale-result rejection, persistence-aware readiness and seamless manual takeover.

The three phases describe source-engineering scope. They do not imply build, test, CI, emulator, device, performance, licensing or release acceptance.

## Current Alpha engineering boundary

At the Alpha implementation baseline inspected for the 28 December 2026 repository audit (`6ce0cd4eca78f1386d54db5ef74748c648996561`), the phase documents record source-engineering closeout for Phases 1–3. The later compliance/documentation follow-ups do not change that engineering acceptance boundary. The remaining work is split into:

- **Engineering follow-through:** user-facing progress is now wired for noise analysis/reduction and metadata-sidecar export in addition to export, Auto Edit/MOLI and proxy flows. The editor layout items below have source-level geometry/animation handling, but their actual rendered behavior remains a device acceptance gate. Keep model capability/readiness reporting truthful.
- **Verification:** builds, tests, CI, physical-device playback, persistence fault injection, model quality, A/V sync, preview/export parity, performance, thermals and interruption recovery.
- **Separately gated features:** SigLIP2/QNN compatibility, specialist-model provenance/licensing and optional capabilities not required for the baseline SABNAM path.

## Editor issues explicitly carried into the next verification cycle

These are acceptance requirements, not claims of runtime resolution:

1. **More panel first-open layout:** no blank/unused bottom region on initial opening; submenu expansion and the preview/timeline measurement must settle consistently from the first frame.
2. **Top-bar spacing and system insets:** remove only unintended duplicate/hardcoded top spacing. Preserve Android status-bar, display-cutout and gesture-safe insets; do not blindly remove root `safeDrawingPadding()`.
3. **Timeline resize and preview video:** as the timeline grows or shrinks, the video frame must resize with the available preview pane, retain the exact project aspect ratio, fit the largest possible rectangle without crop/stretch, and remain centred horizontally and vertically. Validate the actual PlayerView/rendered surface, not only the surrounding Compose frame.
4. **Responsive constraints:** cover portrait/landscape, compact and large windows, font scaling, minimum preview height and immersive preview. The preview's minimum-height clamp must not create an unexplained stale or oversized video surface.

## Verification discipline

Engineering changes are made directly on `Alpha`; do not create a branch or PR. Do not claim an issue is fixed solely because a helper or test was added. Keep source engineering and runtime verification status separate. The agreed sequence is engineering closeout, then test, fix, and retest.


## Preview consistency across editing tools
The editor now has a render-input observer in addition to explicit tool callbacks. Changes to canonical tracks, tracked objects, export render configuration or project aspect ratio trigger a debounced composition refresh, including future/legacy tool mutations that omit a direct refresh call. UI-only track lock, waveform, height and collapse changes do not rebuild the composition. Audio mixer effect changes also request a debounced refresh. Composition generations prevent stale builds from replacing newer edits. Preview is decode/playback work; export encoding remains a separate operation. The source changes do not prove device codec compatibility or guarantee that genuinely unsupported source media can play without a proxy.

Clip and global transitions are now included in the preview composition rather than being excluded from preview mode. The project global-transition list is carried through preview rebuild and decoder-recovery paths, and is part of the render key. The shared fade shader distinguishes white fades from black fades. Visual/GL correctness remains subject to the planned verification cycle.
