# Director X — Implementation Master Plan

**Prepared:** 18 December 2026  
**Target branch:** `Alpha`  
**Planning baseline:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Current decision:** **NO-GO until acceptance evidence is complete**

This plan sequences engineering work from the audited baseline. It is not a claim that any listed item has been implemented or tested. Keep changes focused, preserve the FFmpeg native baseline, and verify each change on the exact candidate SHA.

## Phase 0 — Establish reproducible CI

**Objective:** obtain trustworthy failure signals before feature work.

- [ ] Inspect full logs and test reports for the JVM failures in run [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730).
- [ ] Diagnose API 35, API 36 and API 37 failures independently; record failing test names, stack traces and device output.
- [ ] Inspect the native promotion provenance guard's exact failure output. The missing `actions: read` permission is only a hypothesis until confirmed.
- [ ] If required, grant the minimum read permission and prove the guard works with a negative and positive test.
- [ ] Pin manual audit checkout to the exact dispatch SHA (`github.sha`), not the moving `Alpha` branch name.
- [ ] Make scanner findings visible and enforceable through a final aggregate gate; demonstrate that a deliberately failing scanner makes the workflow fail.
- [ ] Re-run the complete CI matrix on one exact SHA and retain links to all completed jobs and artifacts.

**Exit criteria:** mandatory JVM, static/supply-chain, QA APK/native alignment and API 35/36/37 jobs complete successfully on the same candidate SHA. No finding is hidden by `continue-on-error`, exit-code overrides or skipped suites.

## Phase 1 — Editor timeline workspace resizing

**Objective:** resize the full timeline workspace while the preview adapts correctly.

- [ ] Define one persisted workspace-height model with sensible minimum/maximum bounds and density/window-size handling.
- [ ] Add a draggable resize boundary with clear touch target and accessibility semantics.
- [ ] Add a lock/unlock control beside Undo/Redo; locked state prevents accidental boundary movement.
- [ ] Add an editor-tools height slider that updates the same state as the drag gesture.
- [ ] Persist workspace height and lock preference across editor recreation and app restart.
- [ ] Recompute preview/editor layout constraints when the workspace changes; avoid overlaying, clipping or leaving unused space.
- [ ] Keep track-row height resizing separate from workspace resizing.
- [ ] Add UI/state tests for drag, slider, lock, persistence, rotation/window resize and preview reflow.

**Exit criteria:** manual and automated tests prove both resize controls stay synchronized, lock behavior is reliable, state persists, and preview dimensions adapt without losing editor state.

## Phase 2 — Branding asset integration

**Objective:** use the approved brand assets consistently without breaking image-format handling.

- [ ] Confirm the exact two owner-provided PNG assets are present in the repository before referencing them.
- [ ] Assign the full logo to splash/brand surfaces and the square transparent icon to launcher/app-icon surfaces according to the approved design map.
- [ ] Increase the dashboard brand mark to the agreed visual size without disturbing layout or accessibility.
- [ ] Remove the logo mark from the watermark; retain only the wordmark.
- [ ] Ensure image loading code accepts PNG, SVG and GIF inputs as required; do not claim GIF animation support unless frames and timing are preserved.
- [ ] Add deterministic image-generation/validation tests and inspect rendered launcher, splash, dashboard, settings, editor and watermark outputs.

**Exit criteria:** generated assets match the source PNGs, all requested placements are visually verified, watermark contains no icon mark, and animated GIF behavior is tested rather than assumed.

## Phase 3 — Native debug-symbol evidence

**Objective:** verify native debug symbols for the exact production AAB.

- [ ] Determine the configured NDK/AGP symbol packaging behavior from the actual release build configuration.
- [ ] Add a deterministic verifier for the AAB and symbol artifact; validate expected ABI/library coverage.
- [ ] Fail the release workflow when symbols are missing, empty or mismatched to the candidate build.
- [ ] Retain symbol artifacts and a machine-readable verification report alongside the release evidence.

**Exit criteria:** the verifier passes against the actual AAB and its matching symbols and fails against a deliberately incomplete test fixture.

## Phase 4 — Product acceptance and regression

- [ ] Run media import, project save/reopen, relink, preview, timeline edit, undo/redo, export and cancellation acceptance.
- [ ] Exercise process death, Activity recreation, storage exhaustion, codec/decoder recovery and large media.
- [ ] Verify supported Android API/device matrix, including 16 KB page-size requirements where applicable.
- [ ] Validate model download integrity, cancellation, offline behavior and preview/export parity for enabled AI capabilities.
- [ ] Verify billing and entitlement behavior only against deployed Firebase and Play test configuration; source code is not deployment evidence.

**Exit criteria:** test reports and device evidence are attached to the exact release candidate; unresolved defects remain explicitly open.

## Phase 5 — Release-owner gates

Use [Deferred release work](DEFERRED_RELEASE_WORK.md) and the release checklist for owner-controlled deployment, store and policy steps. These are not completed by engineering source changes. Do not alter licence, security, certificate, signing or key files as part of this plan.

**Exit criteria:** every applicable owner gate is evidenced or marked not applicable with an approved reason. Only then can the release decision be reconsidered.

## Change-control rules

- Work only on the requested integration branch and follow the repository's current review/branch-protection rules.
- Keep each phase in focused commits; do not mix branding, timeline, CI and release changes.
- Preserve FFmpeg AAR/POM, native-lock, provenance, patches and source-offer baseline unless the owner separately authorizes FFmpeg work.
- Never change licence/legal, security, certificate, signing or keystore files in a general cleanup.
- Never claim completion from code inspection alone; cite exact commit, CI run, test report and device evidence.
