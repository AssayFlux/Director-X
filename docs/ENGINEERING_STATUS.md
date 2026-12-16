# Director X Engineering Status

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Audit update:** 12 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch:** `Alpha`  
**Audited source:** `ac334ea02c2fea30d426940ae15043c61dba3143`  
**Release decision:** **NO-GO — not a verified release candidate**

This snapshot separates source-level review, CI evidence, owner-controlled Play Console facts and the Android acceptance suites now enabled in normal CI.

## Test suite status — 12 December 2026

The earlier owner-directed deferral was superseded when the suites were re-enabled. In run [48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987), JVM passed; API 35 ran 57 tests with 6 failures; API 37 recorded 63 results (52 passed, 10 failed, 1 known-assumption). The Android suites are not skipped and are not passing. See [the full report](RELEASE_READINESS_AUDIT_2026-12-12.md).

## Current repository and CI evidence

| Area | Current status | Evidence / interpretation |
|---|---|---|
| Alpha head | Reviewed | `ac334ea02c2fea30d426940ae15043c61dba3143` |
| Timeline toolbar icon imports | Source fix committed | Added explicit `SelectAll` and mirrored `VolumeOff` imports in `TimelineToolbar.kt`; QA compilation passed in run 48985898987. |
| Custom canvas validation message | Source fix committed | Corrected the helper's stale ratio text to match actual accepted bounds: even dimensions 2–8192, ratio 1:10 through 10:1; QA compilation passed. |
| Android API 35 / API 37 | Failed | [Run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987): API 35 57 tests / 6 failures; API 37 52 passed / 10 failed / 1 known-assumption. |
| CodeQL | Passed | Java/Kotlin and Python CodeQL passed in run 48985898987. |
| JVM | Passed | JVM unit tests passed in run 48985898987. |
| Release AAB | Skipped | The optional signed-AAB job did not run in 48985898987; no AAB from this run was produced or verified. |
| Signed AAB / checksum | Not verified in CI run | Preserve the owner-supplied AAB SHA-256; the skipped job produced no checksum evidence. |
| Signing identity | Owner verification required | Compare repository pin and actual keystore certificate with Play Console upload certificate; never infer validity from alias text alone. |
| Version identity | Owner verification required | Gradle currently declares `com.directorx.editor`, versionCode `1`, versionName `v0.1.0`; check Play Console history before changing. |
| Free tier / export watermark | Source paths present | Free tier is the default fail-closed tier; video export injects transparent SVG-derived app mark + “DIRECTOR X”. Runtime output still requires device acceptance. |
| Custom canvas | Source validation supports requested extreme ratios | Model validator accepts 1:10–10:1 with even dimensions 2–8192. UI and export behavior still require runtime acceptance. |
| Billing | Not production-complete | No production Play Billing lifecycle or trusted purchase verification. Do not sell/unlock Plus/Pro in release. |
| Privacy / Data Safety | Source review only | No exact-release network capture, final merged-manifest reconciliation or submitted Play declaration. |
| Licensing | Blocked on owner/legal review | Root LICENSE retains owner/legal placeholders; exact upstream copyright line corrected and ACKNOWLEDGMENTS.md added, but upstream and third-party obligations still require exact release reconciliation. |
| Play Console | Not verified | Listing, declarations, testing track, pre-launch report and rollout remain owner-controlled. |
| Branch protection | Not enabled | Alpha reports unprotected and repository rulesets are empty; issue #12 tracks protection and signing-secret isolation. |

## Changes committed during this audit

1. `TimelineToolbar.kt`: added the correct explicit icon imports. The source references already existed elsewhere in the project; this removes missing-import compile errors, subject to CI confirmation.
2. `Project.kt`: corrected the `CanvasDimensions.requireValid` error message from 1:4–4:1 to the actual 1:10–10:1 policy. No validation limits were changed.
3. `LICENSE`: replaced the ClearCut copyright placeholder with the exact upstream copyright line, verified against the upstream LICENSE.
4. `ACKNOWLEDGMENTS.md`: added a third-party attribution index and release-specific verification warning.
5. `.github/workflows/director-x-acceptance.yml`: removed the unsupported job-level runner context and switched Python renderer installation to an isolated virtual environment.
6. `.gitignore`: explicitly unignored the five linked release documents; corrected the QA job's `alignment` typo and removed stale references to gitignored `CLAUDE.md` / `ROADMAP.md`.

## Functionality inventory and boundaries

The README and `docs/models.md` remain the capability inventory. Current source includes multi-track editing, project persistence/archive transfer, timeline editing, preview/export, audio tools, user overlays/watermarks, custom canvas dimensions, model-gated English captions, background removal, LaMa object removal, stabilization, smart reframe, scene detection, auto color, motion tracking and denoise. These are source-implementation statements, not a claim that every device/media path has passed acceptance.

Not integrated / planned capabilities must remain advertised as planned: AI Green Screen/RVM, Real-ESRGAN upscaling, RIFE interpolation, style transfer, SAM/MobileSAM tap-to-segment, future Moonshine/Sherpa ASR and Kokoro Pro TTS.

Free-tier source policy currently defaults to Free, caps export policy and injects the branded watermark for video exports. Paid entitlements are not commercially usable until Billing and verification exist. For a genuinely free-only first release, all Plus/Pro purchase and unlock claims must be absent or disabled in the production build.

## Remaining non-deferred release blockers

1. Preserve the passing JVM, CodeQL, repository policy and QA APK/native alignment evidence on one exact SHA; fix and rerun API 35/37 failures (#13, #16, #17).
2. Resolve signing workflow issue #12, then execute the protected signed-AAB workflow against that reviewed immutable SHA; verify signer, bundle contents, 16 KB alignment and SHA-256.
3. Confirm release package/version history and upload-key identity with the owner’s Play Console records.
4. Complete release merged-manifest, dependency/native SBOM, actual AAB 16 KB alignment, bundletool size report, vulnerability and independently verifiable provenance checks (#18, #19, #22).
5. Finish source/third-party/model licensing reconciliation; resolve legal placeholders only with owner-approved legal facts.
6. Reconcile privacy policy and Data Safety against the exact release SDK graph and observed device network traffic.
7. Decide free-only scope; remove misleading Plus/Pro purchase/unlock paths if Billing remains deferred.
8. Complete functional/device acceptance for core editing, save/reopen/archive transfer, media import, preview/export parity, watermark, custom canvas extremes, accessibility and large fonts. The three suites have been re-enabled and must pass before release.
9. Complete Play Console listing, declarations, internal testing, pre-launch report and staged rollout decisions.

## Release decision

**NO-GO for Play publication.** Run 48985898987 completed: JVM, CodeQL, repository policy, native advisory and QA APK alignment checks passed, but API 35 and API 37 suites failed. The signed-AAB job was skipped. Accessibility, keyframe, trim/import acceptance, signing workflow security, release AAB alignment, privacy, licensing and Play Console evidence remain unresolved. See [Release Readiness Audit](RELEASE_READINESS_AUDIT_2026-12-12.md) and [Audit Issue Register](AUDIT_ISSUE_REGISTER.md).

Related: [Release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) · [AAB workflow guide](PLAY_STORE_AAB_RELEASE.md) · [Deferred release work](DEFERRED_RELEASE_WORK.md) · [Licensing status](LICENSING_STATUS.md)
