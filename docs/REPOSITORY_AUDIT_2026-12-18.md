# Director X — Repository and Documentation Audit

**Audit date:** 18 December 2026  
**Audited branch:** `Alpha`  
**Audited commit:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Release decision:** **NO-GO**  
**Scope:** repository source/workflow metadata, current GitHub Actions evidence, and documentation inventory. This is a source-and-evidence audit, not a fresh local build or device test.

> This report is the current status reference for the audited Alpha snapshot. Historical reports remain historical. The audit did not modify source code, workflows, FFmpeg assets, or protected licence, security, certificate, signing, or key material.

## Executive summary

Alpha is at the rollback baseline associated with successful production AAB workflow run [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292). That AAB workflow succeeded on this commit. This does **not** mean the complete CI/device acceptance suite is green or that the app is release-ready.

The FFmpeg native promotion baseline remains tied to [run 50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752), source commit `e9021ffb9fc71d2ee859228448f2af2036123ed6`, FFmpegKitNext 9.0.2 and NDK 27.3.13750724. These native promotion records are intentionally outside this documentation refresh.

## Verified repository state

- Alpha head: `06ed7835a661910e31d79e44b49d433be66dc2fe`.
- Production AAB run [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292): build/signing workflow completed successfully on the audited commit.
- FFmpeg baseline run [50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752) is an ancestor of the audited Alpha commit and remains the recorded native baseline.
- No separate Beta branch is part of the active project workflow; Alpha is the integration branch.
- The repository tree contained 989 files at this commit. The documentation inventory includes Markdown, text and HTML records; generated/runtime data and protected legal/security/certificate materials are not treated as editable documentation.

## CI and release evidence

Full Android verification run [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730), on the same commit, did not pass as a whole:

| Job / gate | Observed result |
|---|---|
| Firebase backend policy/type checks | Passed |
| QA APK assembly and native alignment | Passed |
| JVM unit tests | Failed |
| API 35 instrumentation | Failed |
| API 36 instrumentation | Failed |
| API 37 managed-device acceptance | Failed |
| Static analysis / supply-chain | Failed at “Exercise native promotion provenance guard” |

The likely issue with the native provenance guard is missing `actions: read` permission in the full CI workflow: the production AAB workflow has that permission and its provenance verification succeeded. This is a hypothesis until the failing step log is inspected; do not treat it as a proven root cause. The exact JVM and instrumentation failure causes were not available in the run summary and remain unresolved.

The production AAB success proves the dedicated bundle workflow completed; it does not prove JVM/instrumentation acceptance, AAB-derived split validation on devices, or Play Console readiness.

## Engineering audit

### Timeline workspace resizing

The audited baseline has individual track-row height behavior, but no complete vertical resize system for the overall timeline workspace. Missing from the baseline:

- draggable boundary to resize the timeline workspace;
- lock/unlock control alongside Undo/Redo;
- editor-tools height slider;
- persisted workspace height and lock state;
- adaptive preview sizing/layout when the timeline workspace changes height.

The older vertical-resize plan and later implementation attempts are not present in this rollback baseline. This is a source-state finding, not a statement about later unmerged commits.

### Branding

The baseline contains older logo/icon assets and does not contain the two newer user-provided PNG assets discussed in prior work. The dashboard project-list surface still renders the AssayFlux mark at a small size. Branding placement configuration does not establish the requested dashboard/settings/editor placements. The watermark generator composes both the logo mark and wordmark; therefore the requested wordmark-only watermark is not satisfied by this baseline.

The branding generator's GIF path reads and converts an image frame rather than preserving an animated sequence. PNG/SVG/GIF support should be tested separately before making any claim of full animated-GIF support.

### Manual deep-code audit workflow

The manual audit workflow exists, but its enforcement is incomplete:

- several scanners use `continue-on-error: true`;
- Gitleaks is invoked with `--exit-code 0`;
- no final aggregate gate consistently fails the workflow on scanner findings;
- checkout references `Alpha` rather than the exact dispatched `github.sha`, allowing a branch movement to change the audited source;
- source-line pattern checks are heuristic and cannot substitute for semantic review.

Manual audit run [50033856980](https://github.com/AssayFlux/Director-X/actions/runs/50033856980) passed its repository-wide source/security/hygiene job but failed the optional Android lint/JVM test portion at QA JVM tests.

### Native debug symbols

The audited tree did not contain a dedicated AAB native-debug-symbol verification script or a corresponding explicit workflow assertion. A successful AAB workflow alone is not evidence that native debug symbols were packaged, retained and uploaded as intended.

## Protected areas and explicit non-changes

The documentation refresh must not edit or regenerate:

- root or upstream licence texts, licence status, attribution/legal notices, or model licence records;
- security policies, security configuration, threat-model/security records, or security tests;
- certificates, public certificate files, signing identity records, keystores, key records, or signing configuration;
- FFmpeg native AAR/POM, native-lock, provenance, patch, source-offer or related native promotion artifacts.

No protected file is included in this audit's change set. This report records only the boundary; it does not revise protected content.

## Documentation hygiene decisions

- This report is the current audit for the 18 December 2026 Alpha snapshot.
- Older dated readiness and stage-completion reports are retained as historical evidence; their original pass/fail observations are not rewritten as current facts.
- Live index/status pages should point to this report and use the audited SHA.
- A dated report is not “fresh” merely because its date is changed. Its source SHA, run evidence and scope must be re-audited before being called current.
- Claims about tests, deployments, device behavior, legal approval, signing or release readiness require exact supporting evidence.

## Recommended next engineering work

1. Inspect and fix the specific failing JVM and API 35/36/37 instrumentation tests on Alpha.
2. Inspect the native provenance guard log; if confirmed, add the least permission needed and test against the exact checked-out SHA.
3. Make scanner findings enforceable through an aggregate gate; pin audit checkout to the dispatch SHA.
4. Add explicit AAB native-debug-symbol verification.
5. Reimplement the timeline workspace resize/adaptive preview feature against the approved plan.
6. Complete the branding asset/placement/watermark requirements without touching native or protected material.
7. Re-run the complete exact-SHA CI matrix and retain fresh artifact evidence before changing the NO-GO decision.

## Audit limitations

This audit used repository tree/file inspection and GitHub Actions run metadata. It did not run Gradle locally, launch emulators or physical devices, deploy Firebase, access Play Console, verify a release on-device, or inspect private signing material. The JVM/instrumentation/provenance failure root causes require full job logs and test output. Do not report those causes as resolved until reproduced and verified.
