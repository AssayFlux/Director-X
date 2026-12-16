> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

> **Current status — 16 Dec 2026:** Stage 4 source is integrated into Alpha through PRs #50–#52. OTIO external-editor round trips, batch process-death recovery, and a genuinely signed/independently verifiable C2PA MP4 remain acceptance gates. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Stage 4 — Professional Editing and Interoperability

**Branch:** `stage-4/professional-editing`  
**Base:** `stage-3/implementation` at `97b12c8d4fbcce80090b60f5f076f321ef1bd298`  
**Design constraint:** Preserve the existing Director X interface and visual language. This stage adds no redesign.

## Scope and implementation audit

This stage inherits the Stage 3 implementation branch. Repository inspection found substantial Stage 4 foundations already present; the presence of these foundations is not treated as end-to-end acceptance.

### 1. OpenTimelineIO import/export

Existing implementation:
- Kotlin OTIO serializer/parser for Timeline, Stack, Track, Clip, Gap and Transition.
- Rational timebase support, media references, speed effects, text overlays and Director X metadata.
- Import preview is non-mutating; the caller reviews fidelity/media diagnostics before committing one canonical project document.
- Import/export regression tests and a pinned official OpenTimelineIO adapter verification script are present.
- Strengthened the official-adapter round-trip comparison to include track/clip metadata, rational source ranges, transition handles/types, effect parameters, markers and media-reference targets. Its self-test now deliberately mutates transition timing, speed parameters, media references and track metadata to prove that the validator detects loss.

Remaining acceptance:
- Run the official adapter against representative exports produced by the actual Android app.
- Import into clean installs, relink media, and compare tracks, clip order, source ranges, rational timing, transitions, effects, overlays and markers.
- Record interoperability evidence per external NLE and version. Schema validity and synthetic fixtures do not prove universal NLE compatibility.

### 2. Project round-trip compatibility

Existing implementation:
- Versioned project/archive serialization and dependency manifests.
- Archive export/import and recovery paths.
- Project archive round-trip and corpus tests.

Remaining acceptance:
- Run the archive/interchange corpus against representative real projects containing nested/compound clips, mixed audio/video, overlays, transitions, speed curves, effects, captions and linked media.
- Verify clean-install restore, media relinking, canonical project equality and preview/export behavior on supported Android devices.
- Any unsupported/lossy field must be reported before commit; no silent field loss is acceptable.

### 3. Batch export

Existing implementation:
- Persistent, bounded batch plan store with atomic writes, per-project queue retention, config/project fingerprints and explicit review when either changes.
- Queue state supports queued, active, paused, interrupted, failed, cancelled, review-required and completed states.
- UI panel supports queue management, ordering, retry, pause and start.
- Export history records terminal outcomes separately from unfinished queue work.

Remaining acceptance:
- Exercise a multi-item queue across process death, low storage, permission loss, media removal, codec failure and cancellation.
- Verify no duplicate completion, overwritten output, silent queue loss or automatic execution of an interrupted job.
- Verify that each item retains its own immutable export configuration and output destination.

### 4. Resume and interruption recovery

Existing implementation:
- Export history and batch plan retain resumable partial-file metadata.
- Resume requires matching project/config fingerprints, a valid app-owned partial file and an explicit eligibility decision.
- Recovery reclassifies an in-progress batch item as interrupted and does not auto-run it.

Stage 4 hardening:
- Tightened `ExportResumePolicy`: a one-clip timeline is no longer considered resumable if the clip/track carries transitions, transforms, fades, keyframed/other automation, enabled visual effects, grades, masks, captions, tracking/stabilization, non-default blend/opacity/volume, or a track timeline offset.
- Extracted a pure resume-candidate validator and added tests for eligible partials, terminal/non-resumable history states, missing/empty/unowned files, project/config drift, unsupported compositions and mismatches between the persisted partial path and the candidate file.
- Added regression coverage for transitions, transforms, fades, track offsets, active effects and effect keyframes. This prevents resuming a partial render as a plain source sequence after silently dropping edits.
- Added a professional archive round-trip fixture covering rational project frame rate, nested compound clips, visual effects and effect keyframes, head/tail transitions, speed curves, color curves, masks, clip keyframes, captions/word timing, track controls and project metadata.

Remaining acceptance:
- Verify resume with real Media3 partial MP4s on API 35/36/37, including process kill and service interruption.
- Verify unsupported compositions restart safely rather than resuming with lost edits.
- Verify output ownership, fingerprints and partial-file cleanup on device.

### 5. C2PA provenance

Current implementation:
- Builds C2PA 2.4 action assertions from the AI usage ledger.
- Corrected the manifest definition to use claim version 2, the SDK-compatible `claim_generator_info` list, and the MP4 format; removed the invalid placeholder thumbnail assertion (a thumbnail must be a real embedded resource).
- Writes an explicitly labelled unsigned `.c2pa-draft-manifest.json` sidecar when AI disclosure sidecars are requested.
- Availability checks fail closed. The sidecar states that no embedded manifest store or hard binding exists and that it is not a verifiable Content Credential.

**Not complete:** No C2PA signing library/signer bridge is bundled or wired. The official Android SDK 0.0.17 is the selected candidate (release AAR SHA-256: `00fb49538b7c09ae54e39b2f7aaf41eb1c0740df5694ca66cd27de53d5a4889f`). CI now downloads this exact AAR, verifies its digest, extracts its JNI libraries and inspects 16 KB ELF alignment as a non-blocking candidate gate. It must pass that check before entering the app runtime dependency graph. No certificate enrollment, Android Keystore/StrongBox signing, MP4 BMFF hard binding, or post-export C2PA verification is implemented. A production-trusted signing certificate also requires an actual certificate authority/enrollment path; a locally generated self-signed certificate would not establish a trusted signer identity. The draft sidecar must never be described as signed provenance or a Content Credential.

Required completion:
- Select and pin an approved C2PA implementation after license and supply-chain review.
- Implement the supported signer bridge and certificate lifecycle; keep remote signing disabled unless explicitly configured and consented per export.
- Embed the manifest with a valid hard binding, verify it from the completed MP4, and fail closed on signing/binding errors.
- Run native 16 KB alignment, SBOM, dependency/license and device acceptance for the exact shipped binary.

## CI and branch isolation

- Full Android CI now runs on pushes to `stage-4/professional-editing`.
- Pull requests targeting `stage-3/implementation` run the full verification workflow.
- Alpha and Stage 2 are not modified. This branch is based on Stage 3 and remains unmerged.

## Completion rule

Stage 4 is **in progress**, not complete. Completion requires all source changes, focused tests, full CI on one immutable Stage 4 SHA, representative project round-trip evidence, device interruption/resume evidence, external NLE compatibility evidence, and signed C2PA embed/verify evidence. Owner-controlled devices, representative project media and a reviewed C2PA signer/certificate setup are required for the external gates.
