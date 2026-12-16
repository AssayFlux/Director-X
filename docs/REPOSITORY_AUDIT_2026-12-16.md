# Director X — Repository audit and implementation register

> **Historical Alpha snapshot:** This audit records Alpha at `58c2a4643ca67d58848874231c112f057fab9566` at 11:02 UTC. It is not the current Beta source/CI status. See [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) for the active task and subsequent findings.

**Audit timestamp:** 16 December 2026, 11:02 UTC  
**Repository:** `AssayFlux/Director-X` · **Branch:** `Alpha`  
**Audited source SHA:** `58c2a4643ca67d58848874231c112f057fab9566`  
**Release decision:** **NO-GO**  
**Scope:** Recursive Git tree, documentation, stage reports, source/registry claims, branch metadata, merged PR state and Actions run/job metadata. This is not local build, emulator/device, Firebase deployment, Play Console or legal acceptance.

## Executive result

The previous live documents became stale after PR #54 merged. They still described Alpha at `9b04a99f`, treated the callback mismatch as open, and referred to earlier CI runs as current. Alpha is now at `58c2a464`.

PR [#54](https://github.com/AssayFlux/Director-X/pull/54) is merged and:
- Forwards the Boolean import-completion result expected by `createProjectFromImports`.
- Restores retryable incoming-share failure state, retry affordance and stable retry identity.
- Preserves the durable pending-share store and document-import preview/commit/dismiss paths.
- Reconciles selected Stage 1 overlap-sensitive changes without wholesale replacement of newer Alpha implementations.
- Refreshes README, audit/status records, stage reports, docs index and agent guidance.

The previously documented Stage 1 callback regression is corrected in source. **Acceptance is not established:** the current exact-Alpha CI run is still in progress and its static repository-regression step has failed.

## Repository and branch evidence

- Recursive Alpha tree: 1,095 entries; GitHub returned `truncated=false`.
- Current branding assets include `Assets/Director X Launcher Icon.png`, `Assets/Director X Logo .png` and `Assets/Director X Logo .svg`.
- Default branch: `Alpha`; audited head: `58c2a4643ca67d58848874231c112f057fab9566`.
- PR #54 merge commit is the audited Alpha head.
- GitHub branch metadata reports `protected=false`; no required status checks are configured on Alpha.

## Exact-SHA CI evidence

Current Alpha push run [49780454667](https://github.com/AssayFlux/Director-X/actions/runs/49780454667) targets the audited SHA.

| Job | Observed state at audit |
|---|---|
| Firebase backend policy/type checks | **Passed** |
| Static analysis & supply chain | **In progress**; repository/Python/release-metadata regression step **failed**; later checks skipped |
| JVM unit tests | In progress; test step not complete |
| QA APK/native alignment | In progress; assembly step running |
| API 35 instrumentation | In progress; test step pending |
| API 36 instrumentation | In progress; test step pending |
| API 37 managed-device acceptance | In progress; test step pending |

The overall run is not successful. The exact failing repository-regression diagnostic was not captured in this audit; inspect that job's log and fix the specific assertion rather than guessing.

Production AAB workflow [49780986996](https://github.com/AssayFlux/Director-X/actions/runs/49780986996) is waiting. Dispatch [49780951011](https://github.com/AssayFlux/Director-X/actions/runs/49780951011) was skipped. No successful signed AAB, artifact checksum, certificate match or split-validation evidence is established.

Earlier history: Alpha run [49779528518](https://github.com/AssayFlux/Director-X/actions/runs/49779528518) failed on the preceding head. Stage 1 run [49776477407](https://github.com/AssayFlux/Director-X/actions/runs/49776477407) records the earlier callback compile regression before PR #54; it is historical, not the current head's result.

## Stage integration ledger

| Stage | Alpha source integration | Remaining acceptance |
|---|---|---|
| 1 — Core reliability | PRs #53 and #54 merged; callback/retry correction integrated | Current full CI, remaining overlap review, incoming-share process-death and editor lifecycle acceptance |
| 2 — AI engine integration | PR #41 merged | Model/license review, runtime/download integrity and device quality/performance |
| 3 — Capability completion | PR #42 merged | Feature-by-feature end-to-end, cancellation, failure and recovery acceptance |
| 4 — Professional editing | PRs #50–#52 integrated | External-NLE OTIO round trips, batch process-death recovery, signed/verified C2PA |
| 5 — Billing and security | PRs #50–#51 integrated | Firebase deployment, Play products/IAM/App Check/RTDN and real purchase lifecycle |
| 6 — Release readiness | PRs #50–#52 integrated | Branch protection, signed AAB, per-split 16 KB checks, provenance, privacy/legal/store evidence |
| 7 — Editor reliability | PRs #50–#52 integrated | Exact-SHA CI/device acceptance and production release gates |

A merged PR or completion document is not proof that the stage passed its acceptance criteria.

## Feature implementation boundaries

### Editing, projects and media
Source includes multi-track editing, project persistence and Room schema/migrations, autosave/recovery, archive transfer, media import/relink/proxy, preview, export, audio and visual effects. These are source-presence observations, not proof of migration correctness, media round-trip fidelity, codec compatibility, process-death recovery or export parity on devices.

### AI capabilities
`scripts/capability_registry.json` and the generated README table remain authoritative for capability status and declared dependencies. Model-gated paths include Whisper tiny.en captions, MediaPipe segmentation, LaMa inpainting, Real-ESRGAN x4plus upscaling, RIFE v4.9 interpolation, Udnie style transfer and SAM 2.1 image-mode point segmentation. Model-gated does not mean bundled, downloaded, commercially redistributable or device-accepted.

Source paths also include stabilization, smart reframe, scene detection, auto color, HDR capability probing, motion tracking and audio denoise. RVM, SAM video propagation, Moonshine v2, speech synthesis/voice cloning, Demucs, cloud generative video, lip synchronization and offline translation remain planned/incomplete. Verify the registry before changing user-facing claims.

### Stages 4–7
- OTIO adapters exist; real Android-project round trips through external NLEs and media relinking are not evidenced.
- Batch export/recovery structures exist; crash/process-death, storage-loss and resume behavior need device acceptance.
- C2PA emits an explicitly unsigned draft sidecar. No embedded hard binding, trusted signer or independent MP4 verification is claimed.
- BillingClient/Firebase source exists; production deployment, Play products/base plans, IAM, App Check, RTDN and real license-tester evidence are not established.
- Privacy/Data Safety documents remain engineering worksheets/drafts until reconciled with the exact release manifest, SDK graph, observed network traffic and Play Console.
- Release workflows exist; no successful production-signed AAB tied to this SHA is evidenced.

## Documentation findings

Several live status files still referred to the pre-PR #54 head and old callback failure. The Play release master checklist, AAB guide and licensing register also contained duplicate stale audit banners pointing to an older Alpha SHA/run. This refresh synchronizes the live status records and removes misleading current-status banners while preserving historical readiness reports. Legal, privacy, signing and model-license documents are not converted into approvals without external evidence.

## Release and governance blockers

1. Exact Alpha CI is not green; the current static repository-regression step failed and other required jobs have not completed.
2. Alpha branch protection is disabled.
3. No successful production-signed AAB tied to this SHA, signer match, checksum and per-device split validation is recorded.
4. Firebase deployment and Play Console subscription configuration/lifecycle testing are outstanding.
5. Privacy/Data Safety needs exact-release SDK/manifest/network evidence and owner approval.
6. Root LICENSE legal placeholders and third-party/native/model redistribution terms require owner/legal review.
7. FFmpeg upstream promotion provenance is not independently verified; the Stage 6 report records its pinned upstream run as unavailable.
8. C2PA signing, binding and independent verification are not implemented.
9. Play listing, account testing, content rating, declarations and rollout remain owner-controlled.

## Audit limits

This audit did not run Gradle locally, launch an emulator or physical device, inspect local uncommitted files, deploy Firebase, access Play Console, inspect private signing material, capture device network traffic, perform legal review or validate a production AAB. A source file, passing backend job, merged PR, skipped job or pending workflow is not device or release acceptance.
