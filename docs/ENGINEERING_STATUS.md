# Director X Engineering Status

**Audit update:** 11 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch:** `Alpha`  
**Audited source:** `1a9d3ac78e67bcacc840f7acf0ae2b82689e037d`  
**Release decision:** **NO-GO — not a verified release candidate**

This snapshot separates source-level review, CI evidence, owner-controlled Play Console facts and the three test suites explicitly deferred by the product owner. Deferred suites are not counted as passed and are not part of the current completion scope.

## Owner-directed test deferrals

The following are intentionally left untouched and excluded from this work phase:
- JVM unit tests.
- API 35 instrumentation and Room migration tests.
- API 37 managed-device acceptance.

Their jobs remain skipped by the current workflow conditions. This is a recorded scope decision, not a test pass, waiver for a future release, or evidence of runtime acceptance. All other checks and release gates remain in scope.

## Current repository and CI evidence

| Area | Current status | Evidence / interpretation |
|---|---|---|
| Alpha head | Reviewed | `1a9d3ac78e67bcacc840f7acf0ae2b82689e037d` |
| Timeline toolbar icon imports | Source fix committed | Added explicit `SelectAll` and mirrored `VolumeOff` imports in `TimelineToolbar.kt`; compile result must be confirmed by the latest CI run. |
| Custom canvas validation message | Source fix committed | Corrected the helper's stale ratio text to match actual accepted bounds: even dimensions 2–8192, ratio 1:10 through 10:1. |
| Android full verification | Running | [Run 48794239332](https://github.com/AssayFlux/Director-X/actions/runs/48794239332): static/supply-chain and QA APK/native alignment jobs started; the three deferred suites are skipped. |
| Code quality / security | Running | [Run 48794239375](https://github.com/AssayFlux/Director-X/actions/runs/48794239375): Python CodeQL running; Java/Kotlin CodeQL queued. |
| JVM / API 35 / API 37 | Owner-deferred; skipped | Explicitly outside current work scope. Not passed. |
| Release AAB | Workflow configuration corrected; build not run | Removed invalid job-level `runner.temp` reference and moved temporary keystore path creation into the signing step. Python asset renderers now install in a venv. Workflow remains manual-dispatch-only; dispatch against a reviewed SHA is still required. |
| Signed AAB / checksum | Not verified | No signed release bundle from the current audited SHA is evidenced. |
| Signing identity | Owner verification required | Compare repository pin and actual keystore certificate with Play Console upload certificate; never infer validity from alias text alone. |
| Version identity | Owner verification required | Gradle currently declares `com.directorx.editor`, versionCode `1`, versionName `v0.1.0`; check Play Console history before changing. |
| Free tier / export watermark | Source paths present | Free tier is the default fail-closed tier; video export injects transparent SVG-derived app mark + “DIRECTOR X”. Runtime output still requires device acceptance. |
| Custom canvas | Source validation supports requested extreme ratios | Model validator accepts 1:10–10:1 with even dimensions 2–8192. UI and export behavior still require runtime acceptance. |
| Billing | Not production-complete | No production Play Billing lifecycle or trusted purchase verification. Do not sell/unlock Plus/Pro in release. |
| Privacy / Data Safety | Source review only | No exact-release network capture, final merged-manifest reconciliation or submitted Play declaration. |
| Licensing | Blocked on owner/legal review | Root LICENSE retains owner/legal placeholders; exact upstream copyright line corrected and ACKNOWLEDGMENTS.md added, but upstream and third-party obligations still require exact release reconciliation. |
| Play Console | Not verified | Listing, declarations, testing track, pre-launch report and rollout remain owner-controlled. |
| Branch protection | Not enabled | Alpha protection reports disabled; configure required checks and access controls before production release. |

## Changes committed during this audit

1. `TimelineToolbar.kt`: added the correct explicit icon imports. The source references already existed elsewhere in the project; this removes missing-import compile errors, subject to CI confirmation.
2. `Project.kt`: corrected the `CanvasDimensions.requireValid` error message from 1:4–4:1 to the actual 1:10–10:1 policy. No validation limits were changed.
3. `LICENSE`: replaced the ClearCut copyright placeholder with the exact upstream copyright line, verified against the upstream LICENSE.
4. `ACKNOWLEDGMENTS.md`: added a third-party attribution index and release-specific verification warning.
5. `.github/workflows/android-release-aab.yml`: removed the unsupported job-level runner context and switched Python renderer installation to an isolated virtual environment.
6. `.gitignore`: explicitly unignored the five linked release documents; corrected the QA job's `alignment` typo and removed stale references to gitignored `CLAUDE.md` / `ROADMAP.md`.

## Functionality inventory and boundaries

The README and `docs/models.md` remain the capability inventory. Current source includes multi-track editing, project persistence/archive transfer, timeline editing, preview/export, audio tools, user overlays/watermarks, custom canvas dimensions, model-gated English captions, background removal, LaMa object removal, stabilization, smart reframe, scene detection, auto color, motion tracking and denoise. These are source-implementation statements, not a claim that every device/media path has passed acceptance.

Not integrated / planned capabilities must remain advertised as planned: AI Green Screen/RVM, Real-ESRGAN upscaling, RIFE interpolation, style transfer, SAM/MobileSAM tap-to-segment, future Moonshine/Sherpa ASR and Kokoro Pro TTS.

Free-tier source policy currently defaults to Free, caps export policy and injects the branded watermark for video exports. Paid entitlements are not commercially usable until Billing and verification exist. For a genuinely free-only first release, all Plus/Pro purchase and unlock claims must be absent or disabled in the production build.

## Remaining non-deferred release blockers

1. Obtain a successful QA compile, lint, static/supply-chain and QA APK/native alignment result on one exact SHA.
2. Diagnose and successfully execute the manual signed-AAB workflow against that reviewed SHA; verify signer, bundle contents and SHA-256.
3. Confirm release package/version history and upload-key identity with the owner’s Play Console records.
4. Complete release merged-manifest, dependency/native SBOM, 16 KB alignment, vulnerability and provenance checks.
5. Finish source/third-party/model licensing reconciliation; resolve legal placeholders only with owner-approved legal facts.
6. Reconcile privacy policy and Data Safety against the exact release SDK graph and observed device network traffic.
7. Decide free-only scope; remove misleading Plus/Pro purchase/unlock paths if Billing remains deferred.
8. Complete functional/device acceptance for core editing, save/reopen/archive transfer, media import, preview/export parity, watermark, custom canvas extremes, accessibility and large fonts. The three explicitly deferred test suites remain excluded from this phase.
9. Complete Play Console listing, declarations, internal testing, pre-launch report and staged rollout decisions.

## Release decision

**NO-GO for Play publication.** The source/documentation/workflow corrections above are committed. Full CI and CodeQL are now running on the current SHA; no green result is yet available. The signed AAB has not been built; signing, privacy, licensing and Play Console evidence remain unresolved. A green subset of CI does not substitute for the three owner-deferred suites or physical-device acceptance.

Related: [Release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) · [AAB workflow guide](PLAY_STORE_AAB_RELEASE.md) · [Deferred release work](DEFERRED_RELEASE_WORK.md) · [Licensing status](LICENSING_STATUS.md)
