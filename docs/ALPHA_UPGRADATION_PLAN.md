# Director X — Alpha Repository Upgrade & Completion Plan

**Plan date:** 30 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Execution branch:** `Alpha`  
**Audited HEAD:** `560abc570d5416534e23b06fb417cd0fffdf2455`  
**Plan status:** Baseline audit and proposed work plan; tasks remain open until evidence is attached.  
**Product:** Android video editor with SABNAM as its offline, human-style AI editing assistant.

> This document is an engineering roadmap, not a claim that all listed features are missing or that the app is release-ready. It distinguishes source foundations from tested behavior. Update the audit SHA and CI evidence whenever Alpha advances.

## 1. Executive audit

### 1.1 Current repository state

- [x] Confirmed Alpha HEAD: `560abc570d5416534e23b06fb417cd0fffdf2455`.
- [x] Confirmed the latest observed Code Quality run for that commit: [run #1517](https://github.com/AssayFlux/Director-X/actions/runs/52653000249).
- [x] Reviewed current status, repository audit, SABNAM architecture and phase documents, release/legal records, model asset rights register, editor UI sources, media/preview/interchange/engine sources and Code Quality workflow.
- [ ] Re-check CI after this audit and record a new run if required.
- [ ] Complete physical-device acceptance; this remote source audit cannot establish runtime quality.

### 1.2 CI result — important current finding

Run #1517 for commit `560abc570d5416534e23b06fb417cd0fffdf2455` is **CANCELLED**, not green.

| Job | Observed conclusion |
|---|---|
| Repository contracts and Python tests | Success |
| Android tests, compilation, lint and native contracts | Success |
| API 35 instrumentation shard 0 | Success |
| API 35 instrumentation shard 1 | Cancelled |
| API 35 instrumentation shard 2 | Cancelled |
| Overall workflow | Cancelled |

The two cancelled shards mean the full required instrumentation matrix was not verified. Do not describe this run as a passing CI baseline.

### 1.3 Strong foundations already present in source

These items exist as source/documentation foundations. Their presence does not prove full runtime acceptance:

- [x] Android application, Kotlin/Compose UI and editor architecture under `app/`.
- [x] MOLI C++20 orchestration and Android JNI integration.
- [x] MADAM resource admission, memory-pressure handling and model lifecycle foundations.
- [x] Media3 composition preview, generation guards, deferred seek, scrubbing/play-intent coordination and decoder recovery policies.
- [x] Canonical `ProjectDocument`, typed AI request/plan/patch contracts, source identity/fingerprints, revision checks, allowlisted operations, undo and persistence integration.
- [x] SABNAM Phase 1–3 source-engineering closeout is documented. Build, CI, physical-device, performance and quality acceptance remain separate.
- [x] Media Manager recursive asset traversal, missing-source detection, relinking and analysis/annotation foundations.
- [x] Timeline interchange foundations for Director X JSON, OTIO, FCPXML and EDL.
- [x] Audio mixer/effect/mastering, keyframe curve editor, scopes, multicamera panel and export-output verification foundations.
- [x] Capability registry, model asset preparation and dependency/notice generation infrastructure.
- [x] Multiple CI/release workflows for Code Quality, model assets, FFmpeg ABI, billing symbol audit, QA APK and release AAB.

### 1.4 Source-level findings requiring action

| Area | Finding from inspected Alpha source | Required upgrade |
|---|---|---|
| CI | Run #1517 cancelled two of three API 35 instrumentation shards | Restore a fully completed required instrumentation matrix and investigate cancellation/runtime budget. |
| Media Manager | Scan effect observes `context, tracks, imageOverlays, persistedMediaAssets, relinkReports, diagnostics` | Confirm unrelated project edits do not trigger expensive rescans; split scan request from presentation and add explicit refresh. |
| Media Manager | Literal `"Analyzing..."` at approximately line 296 | Replace with localized string resource and accessible progress semantics. |
| Media Manager | Nested `LazyColumn` in panel with `heightIn(max = 420.dp)` around lines 627–628 | Test scroll ownership on small screens and large font scale; avoid competing vertical scroll containers. |
| MultiCam | Visible angle collection uses `.take(4)`; extra angles are counted and disclosed | Add scalable angle browsing/management and synchronized switching; do not silently truncate a professional multicam workflow. |
| Interchange | AAF is explicitly `canImport = false`, `canExport = false` | Keep AAF marked unsupported until a real parser/writer and fidelity tests exist. |
| Preview | `PreviewPanel` uses project-aware sizing, `ContentScale.Fit` and bounded frame sizing | Preserve the implementation and prove timeline resize, centering and preview/export behavior on devices. |
| Editor accessibility | Literal `"Open Project sidebar"` content description around line 707 | Move to resources and test TalkBack/semantics. |
| Architecture | `EditorScreen.kt` ~112 KB; `EditorViewModel.kt` ~355 KB; `MediaManagerPanel.kt` ~84 KB | Incrementally extract cohesive responsibilities with characterization tests; do not perform a high-risk wholesale rewrite. |
| Audio mastering | Preset-driven chain foundations exist | Expose editable parameters and measure rendered loudness/true peak; do not equate preset availability with mastering acceptance. |
| Model capability | Catalogue, installed asset, checksum, runtime-loadable, inference-tested and quality-accepted are distinct states | Surface per-device readiness honestly; hide or label unavailable capabilities. |
| Legal/asset rights | Project licence remains draft; model/non-code assets and exact release inventory need review | Keep public/commercial release blocked until exact artifact rights and owner/legal evidence are cleared. |

### 1.5 Explicitly preserved requirements

- [ ] Preserve the existing collapsible timeline; do not redesign it as a slim timeline without a measured usability reason.
- [ ] Preview must respect project aspect ratio, remain centre-aligned and use the largest frame that fits the available preview pane without stretch or crop.
- [ ] Timeline height changes must resize the actual preview video surface, not only surrounding UI.
- [ ] Every manual and SABNAM edit must affect the same canonical project and remain manually editable.
- [ ] Avoid encoder/decoder errors, stale preview frames, resource leaks and silent project mutation.
- [ ] SABNAM edits existing user footage; it is not a text-to-video generator.
- [ ] Export always requires explicit user approval.
- [ ] Preserve third-party licences, notices and author attribution; do not invent rights or legal identity.

---

## 2. Delivery rules and definition of done

### 2.1 Evidence states

| State | Required evidence |
|---|---|
| Planned | Listed in this plan only |
| Implemented | Reviewed source change and commit |
| Unit-tested | Relevant deterministic tests pass |
| CI-verified | All required workflow jobs pass on the exact commit |
| Device-verified | Named physical devices/Android versions pass acceptance |
| Release-cleared | Privacy, security, billing, asset rights, licences and signed artifact approved |

A source file, passing compile, emulator test or green subset of CI is not proof of all the later states.

### 2.2 Engineering rules

- [ ] Use `ProjectDocument` as the canonical editable project model.
- [ ] Route manual and AI changes through the same validated transaction boundary.
- [ ] Bind async work to project ID, source fingerprints and base revision; reject stale results.
- [ ] Keep stable IDs across trim, split, move, relink, replacement and compound-clip operations.
- [ ] Preserve undo/redo, save/reopen, autosave and process-death recovery.
- [ ] Ensure failed transactions leave the last valid project intact.
- [ ] Preview and export must consume consistent timeline/composition semantics.
- [ ] Cancellation must stop or drain native work before resource leases are released.
- [ ] Model output is untrusted data; never execute model-generated shell commands or arbitrary paths.
- [ ] Do not weaken tests or raise thresholds merely to make CI green. Any changed guard needs a documented invariant and review.
- [ ] Before schema/API changes, inspect migrations, callers, JNI, archive, autosave and compatibility tests.
- [ ] Group related changes, run focused checks, then use one consolidated CI run per batch where practical.
- [ ] Keep legal/commercial approval separate from ordinary engineering and QA CI.

---

# 3. Detailed phased implementation checklist

## Phase 0 — Establish a reliable Alpha baseline

**Priority:** P0 · **Goal:** Know exactly what passes on one immutable commit.

- [ ] Confirm current Alpha HEAD before starting each batch.
- [ ] Re-check [run #1517](https://github.com/AssayFlux/Director-X/actions/runs/52653000249) and record why the two instrumentation shards were cancelled.
- [ ] Inspect job logs and workflow cancellation/concurrency settings; distinguish manual cancellation, superseded-run cancellation, timeout and runner failure.
- [ ] Trigger one fresh Code Quality workflow after baseline triage.
- [ ] Require repository contracts, Android/JVM tests, compilation, lint, native contracts and every instrumentation shard to complete.
- [ ] Record exact test counts, shard counts, emulator API, runner resources and duration.
- [ ] Verify reports/logs upload on both success and failure.
- [ ] Audit workflow triggers, job dependencies, concurrency groups and timeout settings.
- [ ] Verify external GitHub Actions are pinned to immutable revisions and permissions are least-privilege.
- [ ] Confirm QA and production signing secrets are not exposed to untrusted pull-request code.
- [ ] Verify model download steps fetch only assets required by the relevant build/test variant.
- [ ] Create a baseline record containing SHA, workflow URL, all job conclusions and outstanding failures.

**Exit gate**
- [ ] All required CI jobs completed on the same commit.
- [ ] No cancelled, skipped or still-running required job is reported as a pass.
- [ ] CI failure triage is reproducible and documented.

**Deliverable:** Alpha baseline verification record.

## Phase 1 — Project integrity and canonical editing correctness

**Priority:** P0 · **Goal:** Every editing action has deterministic project, preview, undo and persistence behavior.

### 1A. Transaction and document integrity

- [ ] Map all project mutations from gestures, toolbars, panels, import, relink, AI, undo/redo and background jobs.
- [ ] Ensure all mutations pass through one canonical transaction boundary.
- [ ] Validate project identity and expected revision before commit.
- [ ] Make commit atomic; on validation or persistence failure retain the previous valid state.
- [ ] Verify stable clip, track, media, overlay, caption and marker IDs.
- [ ] Verify unrelated entities and metadata survive every patch.
- [ ] Verify manual edits invalidate stale SABNAM preview approval.
- [ ] Verify AI plans/patches cannot overwrite edits made after their base revision.
- [ ] Add race tests for AI planning versus manual edit, save, composition rebuild and cancellation.
- [ ] Add fault-injection tests around journal write, fsync, Room commit, autosave rotation and rollback.
- [ ] Test process kill during edit, save, AI apply, import and export.
- [ ] Test schema migrations and opening older project versions.
- [ ] Test save → close → reopen → exact state comparison.

### 1B. Timeline editing acceptance

- [ ] Test trim-in/trim-out, split, move, duplicate, delete and replace.
- [ ] Test ripple delete/insert with exact downstream frame/time expectations.
- [ ] Test roll, slip and slide behavior; do not expose unsupported operations.
- [ ] Test snapping, markers, playhead alignment and frame stepping.
- [ ] Test multi-select and grouped movement across tracks.
- [ ] Test compound/nested clips, breadcrumbs, entry/exit and selection.
- [ ] Test track lock, mute, solo, hide/show and reorder.
- [ ] Test transitions at boundaries, overlaps and gaps.
- [ ] Test speed, reverse and duration/timebase changes.
- [ ] Test fractional frame rates and drop-frame/timecode conversion where supported.
- [ ] Test large clip counts, long timelines and repeated gesture interactions.
- [ ] Test undo/redo after every edit category.
- [ ] Preserve the current collapsible timeline model and test its resize behavior.

### 1C. Preview geometry and synchronization

- [ ] Add deterministic geometry tests for 16:9, 9:16, 1:1, 4:5, 3:2, 21:9 and custom ratios.
- [ ] Confirm project canvas ratio—not source clip ratio—controls preview frame geometry.
- [ ] Confirm maximum-fit sizing in available pane while preserving ratio.
- [ ] Confirm exact centre alignment in both axes.
- [ ] Confirm timeline height changes recalculate the video frame bounds.
- [ ] Confirm overlays, preview chrome and gesture targets do not distort frame measurements.
- [ ] Test resize while playing, paused, scrubbing, seeking and composition rebuild.
- [ ] Test rapid successive resizes and stale composition generation rejection.
- [ ] Test portrait, landscape, compact, large, tablet and foldable layouts.
- [ ] Measure A/V sync over short and long clips and define tolerance.
- [ ] Compare preview/export frames and audio for the same canonical project.
- [ ] Verify rotation metadata, pixel aspect ratio, colour space and HDR fallback.

### 1D. Recovery and backups

- [ ] Confirm autosave UI reflects durable persistence rather than queued work.
- [ ] Verify recovery after process death at every persistence boundary.
- [ ] Verify backup integrity with hashes and archive validation.
- [ ] Verify restore with missing media and partial dependency sets.
- [ ] Prevent restore from silently overwriting a newer project.
- [ ] Add recovery report and explicit choice when multiple valid candidates exist.

**Exit gate**
- [ ] No known project-corruption path in the tested mutation/recovery matrix.
- [ ] Preview aspect ratio, fit and centre alignment pass all tested layouts.
- [ ] Save/reopen, undo/redo and manual/AI mutations remain consistent.

**Deliverable:** Core editor integrity and preview acceptance report.

## Phase 2 — Media Manager and asset lifecycle

**Priority:** P0/P1 · **Goal:** Large projects remain manageable and missing media can be safely repaired.

### 2A. Scan lifecycle

- [ ] Separate scan command/state from composable presentation.
- [ ] Define explicit triggers: first project open, manual refresh, import completion, relink completion and relevant media changes.
- [ ] Audit the existing `LaunchedEffect(context, tracks, imageOverlays, persistedMediaAssets, relinkReports, diagnostics)` dependency set.
- [ ] Prevent unrelated timeline edits/recompositions from launching a full media scan.
- [ ] Add a visible Refresh/Rescan action.
- [ ] Add progress stages: enumerate, metadata, thumbnail, waveform, proxy, analysis and reconciliation.
- [ ] Add cancellation that stops underlying work and retains last good results.
- [ ] Add retry for failed/partial scan stages.
- [ ] Coalesce repeated scan requests and reject stale scan generations.
- [ ] Handle permission revocation, provider failure, deleted URI, offline storage and cloud-backed content.
- [ ] Keep valid prior metadata if a new scan fails.
- [ ] Localize `"Analyzing..."` and expose accessible progress semantics.
- [ ] Test empty, typical, large, nested, compound and partially missing projects.

### 2B. Inventory and organization

- [ ] Display filename, type, file size, duration, dimensions, frame rate, codec/container and audio channels when available.
- [ ] Display source availability and last-known location.
- [ ] Display usage count and timeline locations for each asset.
- [ ] Add used, unused, missing, offline, proxy and duplicate filters.
- [ ] Add sort by name, type, size, duration, status, usage and date.
- [ ] Search filename and verified metadata/technical tags.
- [ ] Keep technical facts distinct from inferred semantic labels.
- [ ] Make generated tags deterministic and evidence-backed; never fabricate content descriptions.
- [ ] Add bulk select and safe bulk operations.
- [ ] Add duplicate detection using content hashes/fingerprints; never auto-delete.
- [ ] Add unused-media review with explicit confirmation.
- [ ] Add dependency/storage report for originals, proxies, thumbnails, waveforms and caches.

### 2C. Relink and proxy workflow

- [ ] Traverse nested clips, compound clips and overlays when finding missing sources.
- [ ] Match candidates using explicit user choice, fingerprint, size and metadata.
- [ ] Show match confidence and candidate preview.
- [ ] Never relink solely because a filename matches.
- [ ] Show affected timeline instances before applying.
- [ ] Apply relink atomically while preserving clip IDs and edit timing.
- [ ] Test undo/redo and save/reopen after relink.
- [ ] Test duplicate filenames, revoked URI permission and cloud-provider failure.
- [ ] Add proxy identity mapping and stale-proxy detection.
- [ ] Add proxy create/rebuild/remove while preserving originals.
- [ ] Add safe cache cleanup with active-project protection.
- [ ] Add consolidation dry-run listing every dependency.

**Exit gate**
- [ ] Refresh, progress, cancel, retry and partial failure work.
- [ ] Relink works recursively and never silently substitutes a source.
- [ ] Large projects remain responsive without redundant scans.

**Deliverable:** Media Manager v2 acceptance report.

## Phase 3 — Playback, codecs, native resources and export

**Priority:** P0 · **Goal:** A valid project consistently produces a valid playable output.

### 3A. Input compatibility

- [ ] Build supported input matrix by container, video/audio codec, profile, bit depth and chroma format.
- [ ] Query actual runtime device decoder/encoder capability.
- [ ] Test VFR/CFR, mixed frame rates, mixed resolutions and non-zero stream start.
- [ ] Test rotation metadata, edit lists, time bases, long GOP and B-frames.
- [ ] Test high bitrate, high resolution and long duration.
- [ ] Test corrupted/truncated media and unsupported codec UX.
- [ ] Test external audio, multiple audio streams and channel layouts.
- [ ] Test hardware decoder failure and software fallback.
- [ ] Verify fallback does not cause timestamp drift, wrong orientation or memory spikes.
- [ ] Verify MADAM reservations and decoder/native resource release under cancellation.

### 3B. Export preflight and execution

- [ ] Validate source availability, permission, timeline ranges, effects, transitions and output settings before export.
- [ ] Validate storage availability and estimate output size.
- [ ] Add clear blocking errors and non-blocking warnings.
- [ ] Ensure duplicate taps/activity recreation cannot create duplicate jobs.
- [ ] Test cancellation all the way through native job drain.
- [ ] Test process-death recovery and persisted job state.
- [ ] Test queue order, retry, cancellation and failure recovery.
- [ ] Verify Android foreground-service and notification requirements.
- [ ] Do not expose pause/resume unless implemented and tested.
- [ ] Verify partial output cleanup and project remains intact after failure.

### 3C. Output verifier and parity

- [ ] Verify output exists and has non-zero size.
- [ ] Verify container parsing and expected streams.
- [ ] Verify duration, dimensions, frame rate, codec, container and audio properties.
- [ ] Decode sample video frames and audio from completed output.
- [ ] Verify MP4 fast-start behavior when selected.
- [ ] Test in independent Android and desktop players.
- [ ] Test video-only, audio-only, image sequence and mixed A/V exports.
- [ ] Test captions, overlays, transitions, speed/reverse and colour effects.
- [ ] Add golden export fixtures and regression comparisons.
- [ ] Connect `ExportOutputVerifier` findings to user-facing export result and diagnostics.
- [ ] Compare preview and export semantics and document known codec-specific tolerances.

### 3D. Device performance

- [ ] Measure render speed by resolution, frame rate and effect complexity.
- [ ] Measure peak Java/native memory, storage, battery and thermal impact.
- [ ] Stress long playback and long exports.
- [ ] Test low storage, memory pressure, audio focus changes, calls and backgrounding.
- [ ] Verify native crash/failure cleanup and no orphaned worker/resource lease.

**Exit gate**
- [ ] Every advertised export preset passes on declared supported device profiles.
- [ ] Output verifier catches malformed/mismatched exports.
- [ ] No known native resource leak or project corruption in stress matrix.

**Deliverable:** Codec compatibility matrix and export verification report.

## Phase 4 — SABNAM end-to-end AI editing

**Priority:** P0/P1 · **Goal:** AI edits existing footage like a human assistant while remaining transparent and reversible.

### 4A. User workflow

- [ ] Provide one clear SABNAM entry point.
- [ ] Let user choose project/media scope explicitly.
- [ ] Collect brief, duration, aspect ratio, frame rate, language, style and delivery constraints.
- [ ] Support natural-language brief/revision, not only fixed preset intents.
- [ ] Show installed/verified models and capability limits before execution.
- [ ] Show analysis/planning/apply progress, cancellation and resource state.
- [ ] Distinguish unavailable, skipped, failed and completed model steps.
- [ ] Present a reviewable plan and proposed changes before high-impact application.
- [ ] Allow full or selective acceptance/rejection.
- [ ] Explain important editorial decisions and rejected operations.
- [ ] Allow immediate manual takeover without losing AI work.
- [ ] Require explicit approval before export.

### 4B. Evidence and analysis

- [ ] Define bounded contracts for scene, shot, speech, audio, music, subject and motion evidence.
- [ ] Attach provenance, confidence, asset ID and time range to every signal.
- [ ] Keep unverified model outputs out of the planner context.
- [ ] Separate transcript facts from generated suggestions.
- [ ] Evaluate Whisper timestamps, language selection and noisy-audio behavior.
- [ ] Evaluate scene/shot detection against labelled footage.
- [ ] Evaluate beat/onset alignment.
- [ ] Evaluate tracking/reframe quality and consent gates.
- [ ] Bound frames, audio duration, CPU, RAM and temporary storage.
- [ ] Provide deterministic fallback when a model is unavailable.

### 4C. Editorial planner

- [ ] Expand from preset/source-order planning into brief-aware story planning.
- [ ] Support hook, setup, development, payoff and ending structure.
- [ ] Support pacing profiles for tutorial, interview, travel, event, product, social and documentary edits.
- [ ] Add dialogue-first editing and reviewable silence reduction.
- [ ] Suggest B-roll only from existing footage with timestamp evidence.
- [ ] Add music-aware edit points and safe audio transitions.
- [ ] Add shot variety and repetition checks.
- [ ] Explain target-duration underfill/overfill.
- [ ] Add aspect-ratio-aware reframe proposals with manual correction.
- [ ] Generate captions only from verified transcript evidence unless user asks for authored text.
- [ ] Keep generated operations inside typed allowlist and project bounds.
- [ ] Add human-reviewed reference edits and quality scoring.

### 4D. Safe application and revision

- [ ] Bind plans/patches to project ID, source fingerprints, schema and base revision.
- [ ] Validate sources immediately before application.
- [ ] Reject duplicate/conflicting IDs and unsupported operations.
- [ ] Apply atomically through canonical `ProjectDocument`.
- [ ] Test undo/redo for every supported AI operation.
- [ ] Preserve untouched metadata, markers, tracks and media-bin entries.
- [ ] Withhold preview-ready status if persistence or composition rebuild fails.
- [ ] Ensure cancellation cannot publish a partial or stale plan.
- [ ] Ensure manual edits invalidate prior preview approval.
- [ ] Test repeated revision → manual takeover → revision again.
- [ ] Test process death, low memory and model unload/reload.

### 4E. Runtime readiness and quality review

- [ ] Distinguish catalogued, downloaded, checksum-verified, runtime-loadable, inference-tested and quality-accepted states.
- [ ] Show per-device memory/storage/runtime constraints.
- [ ] Benchmark Granite latency, RAM, thermal impact and editorial quality on supported devices.
- [ ] Verify Whisper multilingual transcription and timestamps on real recordings.
- [ ] Verify VAD, YAMNet, EfficientDet and Pose adapters with actual supported assets/devices.
- [x] Integrate SigLIP2 source contract, optional downloader, QNN on-demand feature, UINT16 bridge, inference self-test and MOLI semantic worker; keep capability gated until physical supported-device acceptance and real-media quality checks pass.
- [ ] Review every model/tokenizer/voice/sidecar redistribution right before packaging.
- [ ] Add quality-review findings for black/frozen frames, decode gaps, silence/clipping, audio jumps, timeline gaps/overlaps, caption overflow, crop risk, exposure/colour discontinuity and repetitive shots.
- [ ] Make findings navigable and reviewable; do not silently alter the project.

**Exit gate**
- [ ] SABNAM can take a natural-language brief, analyse local footage, create an editable plan, preview, revise, accept and hand off to manual editing.
- [ ] Every mutation is revision-safe, undoable and persisted.
- [ ] Capability UI matches real device/model state.
- [ ] Export remains user-approved.

**Deliverable:** SABNAM end-to-end and human-reviewed quality report.

## Phase 5 — Timeline, keyframes, effects and colour depth

**Priority:** P1 · **Goal:** Add professional control without destabilizing the core editor.

### 5A. Timeline

- [ ] Complete ripple/roll/slip/slide operations with clear affordances.
- [ ] Add track groups/folders while preserving existing collapse behavior.
- [ ] Add adjustment layers with explicit effect/colour scope.
- [ ] Add nested sequences with defined frame-rate/canvas/audio rules.
- [ ] Add clip replacement preserving timing, transforms and effect/transition relationships.
- [ ] Add precise timecode/frame entry and navigation.
- [ ] Add keyboard shortcuts and command palette for supported hardware keyboards.
- [ ] Add timeline overview and large-project performance metrics.
- [ ] Add version snapshots/edit history.

### 5B. Keyframes and motion

- [ ] Audit current interpolation and serialization behavior.
- [ ] Add Bézier/ease controls and editable tangent handles where missing.
- [ ] Add keyframe copy/paste, snapping and frame-accurate movement.
- [ ] Add motion paths and interpolation for position, scale and rotation.
- [ ] Add keyframes for masks, opacity, colour and effect parameters.
- [ ] Verify keyframes after trim, split, speed changes and nested sequences.
- [ ] Add interpolation boundary and round-trip serialization tests.

### 5C. Effects and compositing

- [ ] Define deterministic effect-stack order.
- [ ] Add reorder, bypass, duplicate, reset and per-effect enable/disable.
- [ ] Add chroma key, spill suppression and edge refinement.
- [ ] Add mask shapes, feather, invert and animation.
- [ ] Add tracked masks only after tracking quality is accepted.
- [ ] Add blend/compositing controls and preview/export parity tests.
- [ ] Add reusable effect presets and adjustment-layer application.
- [ ] Add GPU/CPU fallback and performance/resource cost indicators.

### 5D. Colour

- [ ] Audit existing wheels, curves, HSL and LUT controls against engine behavior.
- [ ] Add secondary colour correction and targeted selection.
- [ ] Add power windows/masks and tracked correction.
- [ ] Add shot matching with reference frame and manual override.
- [ ] Add RGB parade, waveform, vectorscope, false colour and gamut warnings.
- [ ] Validate LUT metadata and import safety.
- [ ] Test Rec.709 and supported HDR workflows on physical devices.
- [ ] Verify colour consistency through preview, proxy and export.

**Exit gate**
- [ ] All creative controls serialize to canonical project state and support undo/redo.
- [ ] Preview/export parity and performance acceptance exist for each feature.

## Phase 6 — Audio post-production

**Priority:** P1 · **Goal:** Make audio processing editable and objectively measurable.

- [ ] Audit mixer routing, track gain, pan, mute/solo and current effect order.
- [ ] Add master bus and submix routing.
- [ ] Add volume/pan automation lanes.
- [ ] Add sidechain/ducking with attack, release and depth controls.
- [ ] Add editable parametric EQ bands, Q, frequency and gain.
- [ ] Add compressor threshold, ratio, attack, release and makeup gain.
- [ ] Add de-esser and monitoring.
- [ ] Add limiter ceiling and true-peak protection.
- [ ] Add noise-reduction preview and adjustable strength.
- [ ] Make mastering presets editable starting points, not opaque locked chains.
- [ ] Add integrated LUFS, short-term/momentary loudness where supported, and true-peak measurement.
- [ ] Add target profiles and preflight/post-export loudness reports.
- [ ] Add mono/stereo/multichannel channel mapping tests.
- [ ] Add dialogue-linked navigation, pause reduction and beat markers.
- [ ] Add voiceover/take workflow only after Android audio focus, permission and interruption behavior is accepted.
- [ ] Test clipping, pumping, phase, mono compatibility and codec output.

**Exit gate**
- [ ] Signal chain is visible and editable.
- [ ] Loudness and true peak are measured from actual rendered output.
- [ ] Automation persists and survives export.

## Phase 7 — Multicam, captions, motion graphics and reframe

**Priority:** P1/P2

### 7A. Multicam

- [ ] Replace the fixed four-angle visible limit with scalable browsing/management.
- [ ] Add angle groups, labels and source metadata.
- [ ] Support waveform/timecode synchronization and manual offset correction.
- [ ] Show synchronization confidence and mismatch warnings.
- [ ] Add synchronized multicam playback and angle switching.
- [ ] Preserve one editable multicam sequence so angle choices can be revised later.
- [ ] Define audio-follow-video versus fixed master audio.
- [ ] Test long-session drift, mixed frame rates/sample rates and missing timecode.
- [ ] Test proxy and export behavior with more than four angles.

### 7B. Captions

- [ ] Verify caption editing, timing, styling and translation end to end.
- [ ] Add supported subtitle import/export formats.
- [ ] Add safe-area/platform layout preview.
- [ ] Add line-break and reading-speed checks.
- [ ] Add language/font fallback and RTL tests.
- [ ] Support burn-in versus sidecar export selection.
- [ ] Verify preview/export parity.

### 7C. Motion graphics

- [ ] Define reusable title/template schema.
- [ ] Add editable text animation presets and keyframes.
- [ ] Add vector/shape overlays where engine support exists.
- [ ] Add lower thirds, callouts and end cards.
- [ ] Validate template formats, font rights and resource bounds.
- [ ] Ensure inserted templates remain editable.

### 7D. Smart reframe/tracking

- [ ] Add source/target aspect-ratio comparison preview.
- [ ] Track subject position with confidence over time.
- [ ] Allow manual correction and keyframe override.
- [ ] Add crop-safe composition around captions and important objects.
- [ ] Keep face/object analysis behind explicit consent and verified model readiness.

**Exit gate**
- [ ] Multicam works with more than four sources and remains synchronized.
- [ ] Captions and templates remain editable and export correctly.
- [ ] Tracking exposes confidence and manual override.

## Phase 8 — Interchange, portability and backup

**Priority:** P1/P2

### 8A. Interchange

- [ ] Maintain capability matrix for Director X JSON, OTIO, FCPXML, EDL and AAF.
- [ ] Keep AAF disabled and clearly labelled unsupported until a real implementation exists.
- [ ] Add import/export fidelity report for unsupported effects, transitions, keyframes, speed, fonts, colour and media references.
- [ ] Preserve timebase, rational timing, fractional frame rates and drop-frame semantics.
- [ ] Add round-trip tests and golden fixtures from real NLE exports for every supported format.
- [ ] Test nested/compound clips and missing media references.
- [ ] Harden XML and archive parsing against untrusted input.
- [ ] Version Director X JSON schema and migration tests.

### 8B. Project portability

- [ ] Add project package manifest for originals, proxies, fonts, LUTs and other dependencies.
- [ ] Add dry-run size estimate and missing-dependency report.
- [ ] Add consolidation into a user-selected folder.
- [ ] Add verified archive create/restore.
- [ ] Add portable project identity and duplicate-project handling.
- [ ] Add user-controlled snapshots/version history.
- [ ] Keep offline editing fully functional.
- [ ] Consider encrypted cloud backup only after consent, retention and deletion policy are defined.

**Exit gate**
- [ ] Supported formats have round-trip/fidelity evidence.
- [ ] Consolidated project opens on another supported device without missing dependencies.

## Phase 9 — UI/UX, accessibility and maintainability

**Priority:** P1

### 9A. Targeted UI fixes

- [ ] Localize Media Manager analysis status and all user-visible hardcoded strings found in audit.
- [ ] Localize Editor sidebar accessibility description.
- [ ] Resolve nested scroll behavior in Media Manager at compact widths and large fonts.
- [ ] Add explicit scan refresh and detailed progress.
- [ ] Verify More panel first-open layout has no blank bottom region or first-frame jump.
- [ ] Audit top-bar spacing and Android insets; remove only unintended duplicate padding.
- [ ] Preserve status-bar, cutout and gesture-safe insets.
- [ ] Test membership/current-plan rows at narrow widths and large font scales.
- [ ] Test dashboard empty/loading/error/large-list states.
- [ ] Test settings/notices offline and long text.
- [ ] Ensure loading, partial, unavailable, failed and cancelled states are distinct.
- [ ] Ensure destructive actions have clear confirmation and recovery.

### 9B. Accessibility and localization

- [ ] Add semantics to every icon-only and gesture-only essential control.
- [ ] Add custom accessibility actions for timeline operations where practical.
- [ ] Test TalkBack focus order and announcements.
- [ ] Test font scales 1.0x, 1.3x, 1.5x and 2.0x.
- [ ] Test RTL and long translated strings.
- [ ] Use locale-safe timecode, file-size, loudness and frame-rate formatting.
- [ ] Verify minimum touch targets and contrast.
- [ ] Test keyboard navigation and hardware shortcuts.

### 9C. Architecture and code health

- [ ] Map `EditorViewModel` responsibilities and identify stable domain boundaries.
- [ ] Extract use cases/coordinators by responsibility with characterization tests.
- [ ] Split `EditorScreen` into focused layout regions and panel hosts.
- [ ] Split `MediaManagerPanel` into scan state, inventory, filters and relink UI.
- [ ] Keep composables presentation-focused and business logic in testable policies/use cases.
- [ ] Avoid duplicate state across UI, ViewModel, project document and engine.
- [ ] Add architecture dependency-direction tests.
- [ ] Keep file-size/complexity guards meaningful; document reviewed budget changes.
- [ ] Do not refactor solely to reduce line count.

**Exit gate**
- [ ] Critical flows work on compact, landscape, tablet/foldable and large-font layouts.
- [ ] Essential editor actions are accessible with TalkBack.
- [ ] Refactors preserve behavior and pass regression tests.

## Phase 10 — CI, native, model and build pipeline

**Priority:** P0/P1

### 10A. Code Quality workflow

- [ ] Audit `.github/workflows/code-quality.yml` job boundaries, triggers and required dependencies.
- [ ] Keep repository, Android/JVM, native and instrumentation evidence independently visible.
- [ ] Ensure every required shard is required for overall success.
- [ ] Investigate why run #1517 was cancelled and whether concurrency policy cancelled in-progress shards.
- [ ] Set emulator resources/timeouts from measured runner capacity and suite duration.
- [ ] Avoid redundant full builds while preserving distinct coverage.
- [ ] Cache only safe dependencies; generated outputs must not become source of truth.
- [ ] Upload test/lint/native/emulator reports even on failure.
- [ ] Add failure summary with first causal step/test.
- [ ] Pin external actions and use least-privilege permissions.
- [ ] Protect secrets from untrusted code.
- [ ] Use concurrency cancellation only for obsolete runs and ensure current run is not accidentally self-cancelled.
- [ ] Document manual rerun and failure triage.

### 10B. Native and FFmpeg

- [ ] Verify CMake configuration/compiler flags for each shipped ABI.
- [ ] Verify expected shared libraries are packaged for every declared ABI.
- [ ] Test JNI declarations/registration against Kotlin interfaces.
- [ ] Add ABI smoke tests loading actual packaged libraries.
- [ ] Test native cancellation, exception translation and cleanup.
- [ ] Verify FFmpeg build flags, linked libraries and ABI manifests match release binaries.
- [ ] Keep restricted GPL/version3/nonfree flags disabled if approved distribution path requires it.
- [ ] Generate corresponding-source and relinking materials for exact shipped FFmpeg binaries.
- [ ] Compare native symbol/dependency inventory to release package.
- [ ] Add native malformed-media and memory stress tests.

### 10C. Models and build assets

- [ ] Pin every model URL to immutable revision.
- [ ] Verify expected byte count and SHA-256 before accepting an asset.
- [ ] Ensure failed downloads never leave partial assets marked ready.
- [ ] Verify Git LFS pointers resolve to expected objects.
- [ ] Make Gradle asset preparation deterministic and idempotent.
- [ ] Separate test-only, QA-only, optional and production assets.
- [ ] Avoid large downloads for tests that do not need them.
- [ ] Generate actual APK/AAB packaged asset inventory.
- [ ] Validate model tensor contracts and runtime/provider compatibility.
- [ ] Record model load time, peak memory, inference latency and thermal behavior.
- [ ] Disable unaccepted model capabilities in user-facing UI.

### 10D. Dependencies and variants

- [ ] Audit Gradle configuration, version catalogs, SDK levels, ABIs, flavors and build types.
- [ ] Verify dependency locking/reproducible resolution.
- [ ] Generate SBOM for every release variant.
- [ ] Reconcile resolved runtime dependencies with in-app notices.
- [ ] Verify shrinker/obfuscation preserves JNI, reflection and model paths.
- [ ] Verify debug/test code is not shipped inadvertently.
- [ ] Measure APK/AAB size and install/storage requirements.

**Exit gate**
- [ ] All required Code Quality jobs pass on one final commit.
- [ ] Native ABI and model checks match packaged artifacts.
- [ ] CI failures are diagnosable and no test is weakened without evidence.

## Phase 11 — Privacy, security, billing, licensing and production release

**Priority:** P0 for public release. These gates must not stop ordinary Alpha engineering or QA.

### 11A. Privacy and data safety

- [ ] Map every analytics, crash, diagnostics, backup, backend and network flow.
- [ ] Capture network behavior from exact release candidate on clean install and normal use.
- [ ] Verify offline editing does not silently upload media/transcripts.
- [ ] Request permissions just in time and only for the feature.
- [ ] Verify consent/withdrawal for microphone, camera, face/object analysis and diagnostics.
- [ ] Verify retention/deletion for account, projects and server records.
- [ ] Reconcile privacy policy and Play Data Safety with observed runtime behavior.
- [ ] Redact paths, names, transcripts and tokens from diagnostics unless user explicitly consents.
- [ ] Verify secrets/private data are not logged.

### 11B. Security

- [ ] Review backend authentication, authorization and tenant/project ownership.
- [ ] Review Firebase rules and production configuration.
- [ ] Review URI/file permissions and local path validation.
- [ ] Harden archive/interchange/XML parsers against traversal, oversized input, entity expansion and decompression bombs.
- [ ] Review native decoder and model parser attack surfaces.
- [ ] Enforce quotas for untrusted media/model input.
- [ ] Review TLS/network security and secret handling.
- [ ] Test account deletion and data deletion end to end.
- [ ] Complete independent security review before public release.

### 11C. Billing

- [ ] Verify Play product IDs/base plans against Play Console.
- [ ] Test purchase, acknowledgement, restore and subscription status.
- [ ] Test pending, cancelled, refunded, expired and grace-period states.
- [ ] Ensure entitlements are not trusted solely from local UI state.
- [ ] Test server-side validation where architecture requires it.
- [ ] Verify subscription management and cancellation path.
- [ ] Verify price, renewal, trial and cancellation disclosures.
- [ ] Test with Play billing test accounts.
- [ ] Verify no advertising SDK/behavior is included, consistent with product direction.

### 11D. Licence and model asset rights

- [ ] Resolve actual rights holder, project ownership scope and contributor/contractor assignments.
- [ ] Obtain qualified legal review of project-authored licence and customer terms.
- [ ] Do not invent licensor identity, jurisdiction, venue or legal contact.
- [ ] Preserve every upstream licence, notice, exception, patent term and nested third-party notice.
- [ ] Reconcile exact release SBOM, submodules, native libraries and packaged assets.
- [ ] Review every model, tokenizer, voice, lexicon, font, icon, dataset and sidecar for redistribution/commercial rights.
- [ ] Record immutable source/revision, SHA-256, licence, attribution and reviewer decision per distributed asset.
- [ ] Exclude or gate uncleared artifacts from public/commercial builds.
- [ ] Verify in-app notices against actual release package.
- [ ] Verify FFmpeg corresponding source/relinking obligations for exact shipped binaries.
- [ ] Do not treat checksum, model card or acknowledgement as redistribution permission.

### 11E. Store and signed artifact

- [ ] Verify package ID, app name, version name and version code.
- [ ] Verify icon, screenshots, store listing, support and privacy links.
- [ ] Verify content rating, target audience and data safety declarations.
- [ ] Verify Play review access instructions and billing disclosures.
- [ ] Build signed AAB from reviewed exact commit.
- [ ] Record AAB hash and signing certificate.
- [ ] Install and smoke-test signed release candidate.
- [ ] Test upgrade from previous production version.
- [ ] Verify startup, import, edit, save, playback and export.
- [ ] Ensure release rights validator is fail-closed and tied to exact source/artifact.
- [ ] Obtain explicit owner/legal go-live approval.

**Current release posture:** NO-GO until rights-holder/legal evidence, model/non-code asset clearance, privacy/security/billing review, physical-device acceptance and exact signed-artifact approval are complete. Continue Alpha engineering and QA in parallel.

---

## 4. Physical-device acceptance matrix

A single emulator is insufficient. Select devices matching the actual declared Android/SoC/memory support.

### 4.1 Device profiles

- [ ] Minimum-supported Android physical device.
- [ ] Current-target Android physical device.
- [ ] Low-memory/entry-level device.
- [ ] Mid-range device.
- [ ] High-end device.
- [ ] Different SoC/vendor codec stack.
- [ ] Tablet or foldable.

Record exact model, Android build, RAM, chipset, free storage and codec capabilities.

### 4.2 Project fixtures

- [ ] Empty project.
- [ ] Small single-video/audio project.
- [ ] Typical multi-track project with overlays and captions.
- [ ] Large project with hundreds of media references.
- [ ] Nested/compound project.
- [ ] Mixed frame-rate/resolution project.
- [ ] High-bitrate and long-GOP media.
- [ ] Portrait, square, landscape and custom canvas.
- [ ] Missing/revoked media permission.
- [ ] Corrupted/unsupported media.
- [ ] SABNAM with available and unavailable models.
- [ ] Multicam with more than four angles.

### 4.3 End-to-end journeys

- [ ] Install → first launch → permission → create project.
- [ ] Import → scan → metadata → thumbnail/waveform → edit.
- [ ] Edit → save → close → reopen → compare project state.
- [ ] Edit → undo/redo → save → reopen.
- [ ] Resize timeline → verify preview size, ratio and centering.
- [ ] Relink missing source → verify nested references and playback.
- [ ] Create/use/rebuild/remove proxy → verify original preserved.
- [ ] Playback → scrub → seek → resume → background/foreground.
- [ ] Export supported presets → verify with independent player.
- [ ] Cancel export → verify native cleanup and project integrity.
- [ ] SABNAM brief → analysis → plan → preview → revise → manual takeover → undo/redo → explicit export approval.
- [ ] Apply memory pressure during preview, AI and export.
- [ ] Test thermal throttling during long playback/export.
- [ ] Interrupt with call/audio focus change and low-storage state.
- [ ] Backup and restore on second device.
- [ ] Purchase/restore/cancel subscription with test account.

---

## 5. Recommended execution batches

Group work so one coherent batch receives focused tests and one consolidated CI run.

### Batch A — CI baseline and test reliability
- [ ] Investigate cancelled run #1517.
- [ ] Verify all required jobs and instrumentation shards on fresh run.
- [ ] Fix only confirmed workflow/test causes.
- [ ] Add CI triage notes and exact baseline evidence.

**Exit:** fully completed CI baseline.

### Batch B — Media Manager
- [ ] Fix scan trigger lifecycle.
- [ ] Localize analysis status.
- [ ] Add refresh, progress, cancellation and retry.
- [ ] Resolve nested scrolling.
- [ ] Add usage/duplicate/dependency visibility and relink confidence.
- [ ] Add large/nested project tests.

**Exit:** reliable scan and media repair lifecycle.

### Batch C — Preview and project integrity
- [ ] Add geometry and timeline-resize tests.
- [ ] Verify centre fit at all ratios and screen sizes.
- [ ] Add project transaction/recovery fault injection.
- [ ] Test preview during rapid edits and playback.

**Exit:** preview and canonical project acceptance.

### Batch D — Playback and export
- [ ] Build codec matrix.
- [ ] Strengthen output verifier and export preflight.
- [ ] Test native cancellation/recovery.
- [ ] Verify independent playback and preview/export parity.

**Exit:** supported export presets pass physical-device matrix.

### Batch E — SABNAM
- [ ] Validate per-device model readiness.
- [ ] Test brief-to-editable-preview end to end.
- [ ] Add human-reviewed editorial quality fixtures.
- [ ] Test stale revision, cancellation, manual takeover and undo.
- [ ] Verify multilingual transcription and unavailable-model fallback.

**Exit:** safe and useful AI editing acceptance.

### Batch F — Professional creative features
- [ ] Complete timeline operations, adjustment layers and nested sequences.
- [ ] Improve keyframes, masks, compositing and colour.
- [ ] Improve audio automation/mastering.
- [ ] Complete scalable multicam.

**Exit:** each feature has serialization, undo/redo, parity and performance evidence.

### Batch G — Portability and production gates
- [ ] Add interchange fidelity and project consolidation.
- [ ] Complete SBOM and asset rights register.
- [ ] Complete privacy/security/billing reviews.
- [ ] Complete signed AAB and device acceptance.
- [ ] Obtain exact-artifact release approval.

**Exit:** evidence-backed release go/no-go.

---

## 6. Definition of done for each feature

- [ ] User story and supported behavior documented.
- [ ] Idle/loading/success/partial/unavailable/failed/cancelled states handled.
- [ ] Input validation and boundary cases tested.
- [ ] Schema and migration impact reviewed.
- [ ] Canonical project mutation path used.
- [ ] Undo/redo behavior defined and tested.
- [ ] Persistence and process-death behavior tested where relevant.
- [ ] Preview/export semantics consistent.
- [ ] Cancellation and resource cleanup tested.
- [ ] Accessibility and localization covered.
- [ ] Performance/memory impact measured.
- [ ] Unit/integration/instrumentation tests pass.
- [ ] Required CI passes on exact commit.
- [ ] Physical-device acceptance completed where hardware/media behavior matters.
- [ ] Documentation and capability registry updated.
- [ ] New dependency/model/data flow receives rights/privacy review.

---

## 7. Top-level progress tracker

| Phase | Workstream | Priority | Initial status | Completion evidence |
|---|---|---:|---|---|
| 0 | CI baseline | P0 | **Open** — run #1517 cancelled | All required jobs on one SHA |
| 1 | Project integrity/preview | P0 | Foundations exist; acceptance open | Transaction, recovery and geometry suite |
| 2 | Media Manager | P0/P1 | Foundations exist; scan lifecycle/UI gaps | Media lifecycle suite |
| 3 | Playback/export | P0 | Extensive source foundations; device proof open | Codec matrix and export report |
| 4 | SABNAM | P0/P1 | Phases 1–3 source closeout documented; runtime/quality proof open | End-to-end and human quality report |
| 5 | Timeline/effects/colour | P1 | Partial foundations; targeted upgrades | Creative workflow suite |
| 6 | Audio finishing | P1 | Mixer/preset foundations; editable measurement work open | Loudness/mastering report |
| 7 | Multicam/captions/motion | P1/P2 | Panels/foundations exist; multicam visible limit four | Creator workflow suite |
| 8 | Interchange/portability | P1/P2 | OTIO/FCPXML/EDL/JSON; AAF disabled | Round-trip/fidelity report |
| 9 | UI/UX/accessibility | P1 | Broad UI; targeted fixes/device tests open | Accessibility/layout report |
| 10 | CI/native/model pipeline | P0/P1 | Workflows exist; reliability/artifact reconciliation open | CI and package inventory |
| 11 | Production readiness | P0 release | **Not cleared** | Approved exact signed artifact |

---

## 8. Final release go/no-go checklist

- [ ] Source frozen at reviewed Alpha commit.
- [ ] All required Code Quality jobs pass on that exact commit.
- [ ] QA APK and signed AAB install and pass smoke tests.
- [ ] AAB hash and signing certificate recorded.
- [ ] Physical-device playback/export matrix passes.
- [ ] Project save/recovery and backup/restore pass.
- [ ] SABNAM end-to-end and manual takeover pass.
- [ ] No unresolved P0/P1 crash, data-loss, corruption or privacy issue.
- [ ] Model capability claims match tested runtime.
- [ ] Exact release SBOM and packaged asset inventory generated.
- [ ] Third-party software and model/non-code asset rights cleared.
- [ ] FFmpeg source/relinking obligations satisfied.
- [ ] In-app notices match actual package.
- [ ] Privacy policy and Play Data Safety match observed behavior.
- [ ] Billing and subscription flows verified.
- [ ] Security review complete.
- [ ] Store listing/support materials ready.
- [ ] Production rights approval tied to exact source and artifact.
- [ ] Owner explicitly approves go-live.

---

## 9. Audit scope, source references and limitations

### Documents inspected

- `docs/CURRENT_STATUS.md`
- `docs/REPOSITORY_AUDIT_ALPHA.md`
- `docs/SABNAM.md`
- `docs/AUTONOMOUS_AI_EDITING_INTEGRATION_PLAN.md`
- `docs/AI_EDITING_PHASE2.md`
- `docs/AI_EDITING_PHASE3.md`
- `docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md`
- `docs/PRODUCTION_RELEASE_RIGHTS_GATE.md`
- `docs/LICENSING_STATUS.md`
- `docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md`
- `docs/DEPENDENCY_INVENTORY_ALPHA.md`
- `.github/workflows/code-quality.yml`

### Source files inspected

- `app/src/main/java/com/directorx/editor/ui/editor/MediaManagerPanel.kt`
- `app/src/main/java/com/directorx/editor/ui/editor/MultiCamPanel.kt`
- `app/src/main/java/com/directorx/editor/ui/editor/PreviewPanel.kt`
- `app/src/main/java/com/directorx/editor/ui/editor/EditorScreen.kt`
- `app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt`
- `app/src/main/java/com/directorx/editor/engine/TimelineExchangeEngine.kt`
- `app/src/main/java/com/directorx/editor/engine/CapabilityRegistry.kt`
- `app/src/main/java/com/directorx/editor/engine/ExportOutputVerifier.kt`
- `app/src/main/java/com/directorx/editor/engine/AudioMasteringEngine.kt`

### Limitations

This was a remote GitHub source/documentation and workflow-metadata audit. It did not run Gradle locally, launch the app, inspect every first-party source file line-by-line, independently audit every vendored upstream file, test physical hardware, measure model quality/performance, capture release network traffic, perform penetration testing or grant legal clearance. Any item requiring those forms of evidence remains open until verified.

**Audit baseline:** `560abc570d5416534e23b06fb417cd0fffdf2455`  
**Observed CI:** [Code Quality #1517 — cancelled](https://github.com/AssayFlux/Director-X/actions/runs/52653000249)
