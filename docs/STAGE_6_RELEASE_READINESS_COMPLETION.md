> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

> **Current status — 16 Dec 2026:** Stage 6 source/workflow integration is present in Alpha through PRs #50–#52. The exact current Alpha candidate is not CI-green; signed AAB, branch protection, 16 KB split validation, privacy/legal review and Play Console evidence remain release gates. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Stage 6 — Release Readiness, Privacy and Security Verification

**Branch:** `stage-6/release-readiness`
**Base:** `stage-5/billing-security` at `b0314f5d33f692bfe5a95e5faf6b307a36703bed`
**Design constraint:** Preserve the existing Director X interface. No redesign or Alpha changes are part of this stage.

## Scope

Stage 6 closes repository-controlled release engineering gaps after billing/security source integration:

1. Verify the exact signed production AAB, not just QA APKs.
2. Preserve API 35/36/37, JVM, backend and supply-chain gates.
3. Make release/privacy acceptance evidence explicit and reproducible.
4. Keep production signing owner-approved and secrets narrowly scoped.
5. Add security and release evidence requirements for archive/import, recovery, dependencies, privacy and store declarations.

## Implemented on this branch

- Added Stage 6 push and pull-request triggers to Android full verification. The Stage 6 PR targets Stage 5; the test matrix remains API 35, 36 and 37.
- Added a mandatory `scripts/check_16kb_alignment.py` invocation against the actual signed `.aab` in the production AAB workflow. This checks every packaged native shared library and fails closed for malformed ELF libraries. QA APK alignment alone is no longer the only automated alignment evidence for a production bundle.
- Kept production signing restricted to the Alpha ref, manual confirmation, the existing protected GitHub Environment approval gate, exact checked-out commit, and the single signing step that receives secrets. No credentials or key material are added to the repository.
- Added this stage record to distinguish source-level implementation from owner-controlled production acceptance.
- Increased Android lint dependency-resolution retry/backoff from three short retries to five progressively longer retries for Maven Central/network throttling. Non-network lint failures still fail immediately.
- Updated accessibility smoke tests to scroll timeline controls fully into the viewport before running the unchanged Android touch-target validator; no 48dp checks are disabled or reduced.
- Updated the keyframe gesture QA path to scroll the fixture clip into view before selecting it, retaining the original timeout and keyframe/undo assertions.
- Classified the real-codec batch service-timeout test as physical-device acceptance, matching the existing single-export timeout test. Emulator codec startup failures are not treated as proof of an application defect; physical-device acceptance remains required.

## Additional implementation hardening

- Added a direct Kotlin Compose compiler plugin module mapping and a Google-hosted Maven Central mirror fallback to improve clean-runner dependency resolution. Plugin version remains pinned by the version catalog; no version downgrade or cache dependency is introduced.
- Added a source-level responsive editor scroll policy: large accessibility font scales use the scrollable editor layout, and available height uses the smaller of decor-root and current app-window measurements. Unit tests cover 200%/300% font scales and constrained windows.
- Added an explicit semantics tag to the bottom tool-tab rail and made keyframe QA scroll the compact lazy tab rail to the More item before activating it. This preserves the real user scroll interaction rather than assuming an off-screen lazy item is composed.
- Hardened keyframe and undo-history QA dismissal to inspect the active editor root and use the editor's production back-dismissal path only if the close tap has not committed the closed state.
- Extended the protected production AAB workflow with a SHA-256-pinned bundletool 1.18.3 download, AAB validation, device-specific APK-set generation for arm64-v8a and x86_64 API 37 profiles, per-split 16 KB ELF/ZIP alignment checks, and a per-device download-size report. The exact signed AAB remains the input to every check.

- The FFmpeg promotion verifier now checks the actual upstream GitHub Actions run, exact upstream head SHA, successful completion, and retained AAR/POM bytes from that run's artifacts. Production signing runs this check before the secret-bearing signing step. The currently pinned upstream run `44905134014` returned HTTP 404, so the release gate correctly fails closed until a new retrievable upstream promotion record is supplied; no provenance was fabricated.

## Required automated verification

- Full Android workflow: backend TypeScript policy tests, JVM tests, static/supply-chain checks, QA packaging, API 35 and API 36 instrumentation, API 37 managed-device acceptance.
- Production AAB workflow, when owner-dispatched from Alpha: pinned signing identity verification, AAB signature verification, exact AAB 16 KB native alignment, SHA-256 and build metadata.
- Inspect the workflow artifacts and logs for the same immutable commit. A green QA build does not substitute for a signed AAB run.

## Owner-controlled acceptance — not claimable from source changes

- Configure/review branch protection and required status checks for Alpha and release PRs.
- Review the production GitHub Environment's required reviewers and seven environment secrets. Keep private keystores and passwords outside Git.
- Confirm Play Console upload certificate, app-signing certificate, package identity, version-code history and target API requirements.
- Run the signed-AAB workflow on the reviewed Alpha SHA; retain AAB, SHA-256, signer fingerprint, workflow run URL and build metadata in a private release record.
- Use bundletool and supported 16 KB devices to validate bundle-derived APK splits, install/upgrade and startup on 16 KB and standard-page devices. The in-workflow AAB ELF check does not replace installability testing.
- Capture exact-release network traffic for clean install, editing, import/export, model downloads, diagnostics, metrics consent off/on, update checks and each enabled provider. Reconcile the merged release manifest and resolved SDK graph.
- Complete Play Data Safety, privacy-policy URL, public account-deletion URL, content rating, target audience, app access and all Play Console declarations from observed behavior.
- Complete legal review of ownership, third-party licenses, model terms, FFmpeg source-offer obligations, branding and public license placeholders.
- Verify Firebase deployment and real Play license-tester lifecycle before offering Plus/Pro.
- Complete adversarial archive/XML/JSON/media/URI/deep-link/backup tests and physical-device functional/accessibility/performance acceptance.

## Status

**Stage 6 is in progress until full CI passes on one immutable Stage 6 commit and owner-controlled release evidence is recorded.** The branch does not publish an AAB, deploy Firebase, alter Play Console, resolve legal placeholders, or claim a production release is ready.

No Alpha, Stage 2, Stage 3, Stage 4 or Stage 5 branch is modified by this Stage 6 branch. The Stage 6 branch remains unmerged.
