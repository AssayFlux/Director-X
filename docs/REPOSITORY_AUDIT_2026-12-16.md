# Director X — Repository audit and implementation register

**Audit timestamp:** 16 December 2026, 10:41 UTC  
**Repository:** `AssayFlux/Director-X`  
**Branch:** `Alpha`  
**Audited source SHA:** `9b04a99fc38375be723f95819b815a94ca1dcada`  
**Release decision:** **NO-GO**  
**Scope:** Git tree, source, tests, capability registry, build configuration, workflows, PR integration state and CI logs. This is not a local device or production-service acceptance.

## Executive result

Alpha now contains the Stage 1 non-overlapping integration from PR #53 and the Stage 4–7 source integrations from PRs #50–#52, in addition to Stage 2 and Stage 3 integrations from PRs #41–#42. This corrects the older audit snapshot that described PR #53 and Stage 4–7 work as not integrated.

The merge state must not be confused with successful verification. PR #53's exact PR run failed because `ProjectListScreen.kt:154` wired a `() -> Unit` callback to `ProjectListViewModel.createProjectFromImports(onFinished: (Boolean) -> Unit)`. That single Kotlin compilation failure prevented the JVM suite, QA APK build and API 35/36/37 instrumentation from reaching their tests. Static analysis also failed at the Kotlin compile/lint step. Firebase backend checks passed.

A follow-up fix is being prepared on branch `fix/stage1-import-retry-and-docs`; it restores the missing failed-import state, retry token and retry affordance from the Stage 1 design while preserving Alpha's durable share store and document-import path. This branch is not yet merged or verified.

## Repository inventory

| Item | Count / observation |
|---|---:|
| Tracked Git blobs | 974 |
| Markdown files under `docs/` | 24 |
| JVM Kotlin test files | 335 |
| Android instrumentation Kotlin test files | 29 |
| QA instrumentation Kotlin test files | 3 |
| Backend test/spec files | 3 |
| Capability registry entries | 15 |
| Dependency registry entries | 11 |
| Room schema | Version 11; migrations 1→11 |

Counts are tracked-file inventory only, not executed test counts. The complete recursive tree was returned without truncation.

## Current Alpha CI evidence

- Alpha SHA: `9b04a99fc38375be723f95819b815a94ca1dcada`.
- PR #53 run [49776477407 / run #1229](https://github.com/AssayFlux/Director-X/actions/runs/49776477407): completed **failure**.
- Alpha push run [49777480089 / run #1230](https://github.com/AssayFlux/Director-X/actions/runs/49777480089): **pending** at audit time. No result is inferred from pending.
- Firebase backend policy/type checks in run #1229: **passed**.
- JVM, QA APK/native alignment, static/lint, API 35, API 36 and API 37: **failed before complete acceptance**.

### Root cause from CI logs

The repeated compile diagnostic in JVM, QA APK, API 35 and API 36 jobs was:

```text
ProjectListScreen.kt:154:30
Argument type mismatch: actual type is '() -> Unit',
but '(Boolean) -> Unit' was expected.
Task :app:compileQaKotlin FAILED
```

The ViewModel calls `onFinished(importSucceeded)` from its `finally` block and uses the Boolean to distinguish a successful commit from a retryable failure. The current Alpha screen passed `onPendingImportHandled` directly, losing the result. API instrumentation did not establish functional failures in this run; it was blocked by compile failure. API 37's managed-device job also ended in failure before its test baseline could be accepted. The static job's native/branding/repository regression checks completed before the compile/lint failure.

## Stage and PR integration ledger

| Stage | Integration state on Alpha | Source / acceptance boundary |
|---|---|---|
| 1 — Core reliability | PR #53 merged at `9b04a99`; 10 clean files and 9 reconciled edits were included | Seven overlap-sensitive files were deliberately not fully ported; current retry callback compile defect and missing retry UX are under repair |
| 2 — AI engine integration | PR #41 merged | Several engines are source-integrated and model-gated; additional planned engines and model/license reviews remain |
| 3 — Partly implemented capabilities | PR #42 merged | Source wiring expanded; per-feature runtime/device acceptance remains |
| 4 — Professional editing | Stage 4 source integrated via PRs #50–#52 | OTIO external round-trip, batch process-death recovery and verifiable signed C2PA remain |
| 5 — Billing and security | Stage 5 source integrated via PRs #50–#51 | Firebase deployment, Play Console configuration and real purchase lifecycle acceptance remain |
| 6 — Release readiness | Stage 6 source/workflow integration included via PRs #50–#52 | Branch protection, signed AAB, provenance and owner-side release evidence remain |
| 7 — Editor reliability | Stage 7 source integration included via PRs #50–#52 | CI compile fix and exact-SHA API/device acceptance remain |

PR #53's merge did not resolve all Stage 1 overlap-sensitive changes. The next audit must compare the remaining Stage 1 branch deltas against the current Alpha implementations rather than blindly copying old files.

## Feature implementation status

### Editing, media and project lifecycle

Source includes multi-track editing, trim/split/speed, transitions, keyframes, history/undo, project persistence, Room schema v11 and migrations, autosave/recovery, archive transfer, media import/relink/proxy, preview and export components. This confirms source presence only. Migration on-device, media lifecycle, preview/export parity and process-death recovery still require successful candidate tests.

### AI capability state

The checked-in `scripts/capability_registry.json` is authoritative for the generated capability inventory. It currently contains 15 capabilities and 11 dependency records.

- Model-gated source paths: Auto Captions (Whisper tiny.en English), Background Removal (MediaPipe), Object Removal (LaMa-Dilated), Video Upscaling (Real-ESRGAN x4plus), Frame Interpolation (RIFE v4.9), Style Transfer (Udnie Fast Neural Style), Tap-to-Segment (SAM 2.1 image mode).
- Reachable source paths: Stabilization, Smart Reframe, Scene Detection, Auto Color, HDR encoder capability probe, Motion Tracking and Audio Denoise.
- Planned/unintegrated examples: RVM AI Green Screen, additional learned style models, SAM video propagation, Moonshine v2, Kokoro/Piper/XTTS, Demucs, cloud generative video, lip synchronization and offline translation.

A registry status of `available` with `model_gated` does not mean a model is bundled or downloaded. Do not add weights with unclear commercial licenses or fabricated checksums/URLs.

### Stage 4–7 implementation boundaries

- OTIO import/export adapters exist; representative cross-editor project round trips and relinking remain unaccepted.
- Batch export and recovery structures exist; process-kill/crash resume needs device acceptance.
- C2PA source is a draft/unsigned path; real manifest signing, MP4 binding and independent verification are not complete.
- BillingClient and Firebase Functions source exists; live project deployment, Play products/base plans, IAM/App Check/RTDN and full lifecycle tests remain.
- Privacy dashboards/worksheet and deletion source exist; exact-release merged manifest, SDK graph, network capture and Play Data Safety declarations remain owner/release gates.
- Release workflows exist; no exact-commit production-signed AAB and Play internal-track evidence is recorded here.

## Release and governance blockers

1. **CI is not green.** The exact PR #53 run failed and Alpha run #1230 was pending at this audit.
2. **Branch protection:** prior live GitHub branch metadata reported `Alpha protected=false`; owner/admin configuration and required checks are outstanding.
3. **Production artifact:** no signed AAB, checksum and certificate match tied to this Alpha SHA were evidenced.
4. **Firebase/Play Billing:** source integration is not deployed/accepted against live Firebase and Play Console.
5. **Privacy/Data Safety:** worksheet and policy copy remain drafts pending exact-release evidence and owner/legal approval.
6. **Licensing:** root `LICENSE` contains legal placeholders; legal identity/ownership/jurisdiction must be supplied by the owner/legal reviewer.
7. **Native provenance:** upstream FFmpeg promotion provenance must be independently verified; local self-test manifests are not upstream attestations.
8. **Play Console:** listing, testing, declarations, account verification and rollout are owner-controlled.

## Documentation quality findings

The prior README and several live status documents still pointed to audited SHA `71161c5`, described Stage 1 and Stage 4–7 as absent from Alpha, and mixed old CI status with current source claims. Those statements are superseded by this audit. Historical reports dated 12/13 December are retained as historical records, not rewritten as if their original observations occurred on 16 December.

The README has been reduced to a current product/engineering overview and links to the active source-of-truth documents. The generated capability and dependency tables remain bounded by their required markers and must be refreshed with `scripts/generate_capability_registry.py`.

## Audit limits

This audit used GitHub source/tree/PR/Actions metadata and downloaded CI logs. It did not run Gradle locally, launch an emulator or physical device, deploy Firebase, access Play Console, inspect private signing material, capture device network traffic or validate a production AAB. A source file, test file, PR merge or pending workflow is not acceptance evidence.
