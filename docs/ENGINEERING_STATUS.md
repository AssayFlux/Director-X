# Director X — Engineering Status

**Updated:** 16 December 2026, 10:41 UTC  
**Alpha SHA:** `9b04a99fc38375be723f95819b815a94ca1dcada`  
**Decision:** **NO-GO for production / Google Play release**

> This is the live status summary. The [repository audit](REPOSITORY_AUDIT_2026-12-16.md) contains the detailed source, stage, CI and release evidence. Dated readiness reports are historical snapshots.

## Current CI

- PR #53 exact candidate run [49776477407](https://github.com/AssayFlux/Director-X/actions/runs/49776477407) failed.
- Alpha push run [49777480089](https://github.com/AssayFlux/Director-X/actions/runs/49777480089) was pending at the time of this update.
- Firebase backend policy/type checks passed on the PR candidate.
- JVM tests, QA APK/native alignment, static/lint and API 35/36/37 jobs failed because Kotlin compilation stopped at `ProjectListScreen.kt:154`: a zero-argument callback was supplied where `(Boolean) -> Unit` is required by `createProjectFromImports`.
- The Android instrumentation suites therefore did not complete their acceptance tests in that run.

A repair branch, `fix/stage1-import-retry-and-docs`, restores Boolean-aware import completion, retry state and the retry UI while preserving Alpha's durable pending-share store and document-import implementation. It is not yet merged or CI-verified.

## Stage integration

| Stage | Alpha status | Remaining |
|---|---|---|
| 1 — Core reliability | PR #53 merged | Complete remaining overlap-sensitive changes; fix compile defect; pass device/JVM acceptance |
| 2 — AI integration | PR #41 merged | Model/runtime/license gaps and device acceptance |
| 3 — Capability completion | PR #42 merged | Verify every feature's end-to-end behavior |
| 4 — Professional editing | Integrated via PRs #50–#52 | OTIO round-trip, batch recovery acceptance, signed C2PA |
| 5 — Billing/security | Integrated via PRs #50–#51 | Live Firebase/Play configuration and lifecycle tests |
| 6 — Release readiness | Integrated via PRs #50–#52 | Branch protection, signed AAB, provenance, privacy/legal/store evidence |
| 7 — Editor reliability | Integrated via PRs #50–#52 | Exact-SHA API35/36/37/JVM/QA acceptance |

A merged stage is not automatically a completed or accepted stage.

## Product source status

- Core timeline, projects, media, preview, export, audio, effects and recovery source are present.
- AI availability and model requirements are defined by `scripts/capability_registry.json`; model-gated features require explicit model downloads and device validation.
- RVM, additional learned styles, SAM video propagation, Moonshine v2, Kokoro/Piper/XTTS, Demucs, cloud generative video, lip synchronization and offline translation remain planned or incomplete.
- OTIO, batch export/recovery and billing have source implementations but need external/end-to-end acceptance.
- C2PA remains draft/unsigned; no independently verifiable signed MP4 provenance is claimed.

## Release blockers

1. Exact Alpha CI not green.
2. Alpha branch protection was reported disabled by GitHub branch metadata.
3. No production-signed AAB tied to the audited SHA and validated across bundle-derived APK splits.
4. Firebase deployment, Play products/base plans, IAM/App Check/RTDN and license-tester lifecycle remain unverified.
5. Privacy/Data Safety and legal licensing approval remain outstanding.
6. Root LICENSE legal placeholders require owner/legal input.
7. Play Console listing, account verification, testing and rollout evidence remain owner-controlled.

## Evidence policy

Never call a workflow pass until it is completed with `conclusion=success` on the exact candidate SHA. Never infer runtime availability from a UI affordance, model URL, dependency declaration, test-file presence or source-only adapter. Do not weaken or skip a failing test to obtain a green result.
