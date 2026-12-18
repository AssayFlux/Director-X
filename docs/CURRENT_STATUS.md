# Director X — Current Status and Action Register

**Status reviewed:** 18 December 2026  
**Active branch:** `Alpha`  
**Alpha documentation baseline before this consolidation:** `d76f3a90a8155ec900a5bb297106e7094bb6659f`  
**Audited application/source baseline:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Release decision:** **NO-GO**

This is the single current engineering status document. It replaces duplicate baseline, engineering-status, issue-register, dated-audit, stage-completion and implementation-plan documents. It is not a claim that new builds or device tests were run during this documentation consolidation.

## Verified repository and CI state

- Production AAB workflow [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292) succeeded on the audited source baseline.
- Full Android verification [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730) failed overall:
  - Firebase backend policy/type checks: passed.
  - QA APK assembly and native alignment: passed.
  - JVM unit tests: failed.
  - API 35 instrumentation: failed.
  - API 36 instrumentation: failed.
  - API 37 managed-device acceptance: failed.
  - Static/supply-chain: failed at native promotion provenance guard.
- Manual deep-code audit [50033856980](https://github.com/AssayFlux/Director-X/actions/runs/50033856980) passed its repository-wide source/hygiene job but failed its optional QA JVM test portion.
- FFmpeg native preservation reference: workflow [50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752), source `e9021ffb9fc71d2ee859228448f2af2036123ed6`, FFmpegKitNext 9.0.2 and NDK 27.3.13750724. Do not alter its native artifacts, lock, provenance, scripts, workflows or engine integration during unrelated work.

A successful AAB workflow does not establish full CI acceptance, device acceptance, native debug-symbol completeness, Play Console readiness or release approval.

## Current engineering findings on the audited source baseline

1. **Timeline workspace:** the complete vertical workspace resize, lock/persist behavior and adaptive preview reflow were not present in the audited source baseline. Individual track-row sizing is a separate behavior.
2. **Branding:** the two newer requested PNG assets were not present in the audited source baseline; the watermark generator still combined the mark and wordmark. Animated GIF preservation was not established.
3. **Manual code audit:** the workflow existed, but scanner findings were not consistently enforced and checkout was branch-based rather than pinned to the dispatched commit SHA.
4. **Native debug symbols:** addressed in the production AAB pipeline with `release.ndk.debugSymbolLevel = SYMBOL_TABLE` and a bundle-content verification/manifest step. The exact candidate still needs a successful production AAB run to prove the symbols are present.
5. **Release services:** Firebase source checks are not proof of production deployment. Play products, RTDN, IAM, signing, internal-track installation and Play declarations require owner-controlled evidence.

These are findings against the named audited source SHA, not claims of a fresh source audit at a later code commit. Re-audit before closing any item.

## Required work, in priority order

1. Inspect exact logs and test reports for JVM, API 35, API 36 and API 37 failures; fix causes without weakening tests.
2. Inspect the native provenance guard failure log. The missing `actions: read` permission was only a hypothesis in the audit, not a confirmed root cause.
3. Make manual scanner findings enforceable through a final aggregate gate and pin the audit checkout to the exact dispatched SHA.
4. Add an explicit AAB native-debug-symbol packaging/retention verification gate.
5. Implement and test timeline workspace vertical resizing, lock/persistence and adaptive preview layout against the approved interaction requirements.
6. Complete branding placement and wordmark-only watermark behavior; test PNG, SVG and animated GIF handling independently.
7. Re-run the complete exact-SHA CI/device matrix. Change the NO-GO decision only after all required evidence and owner-controlled release gates pass.

## Release gates

- Exact candidate SHA passes required JVM, lint, static/supply-chain, API 35, API 36 and API 37 acceptance.
- Production AAB, signing identity and native symbols are verified for that exact candidate.
- FFmpeg native promotion provenance and all ABI artifacts pass their existing guards.
- Firebase deployment/configuration, App Check, Firestore/Functions, RTDN and Play product lifecycle are verified by the owner where applicable.
- Privacy, Data Safety, licensing, attribution and Play Console declarations are reviewed and approved.
- Signed bundle-derived APKs install and pass import, edit, save, preview and export acceptance on supported devices.
- Owner explicitly approves release.

## Preservation boundaries

Do not modify, move, rename, delete, regenerate or reformat:
- licence/legal texts, acknowledgments, notices and model licence records;
- privacy policy and Play Data Safety records;
- security policies, security configurations, security tests and security records;
- certificates, signing identity records, keystores, keys and signing configuration;
- FFmpeg native AAR/POM, native lock, provenance, patches, source-offer records, workflows, scripts and engine integration.

The operational guides retained separately are Firebase setup, Google Play Billing, Google Play release checklist, production AAB release, secret-code administration, AI model notices/model catalogue and FFmpeg native promotion. Their technical instructions must be checked against current code before execution.

## Evidence limitations

This status consolidates the last available repository and Actions audit evidence. No local Gradle build, emulator/physical-device test, Firebase deployment, Play Console operation or private signing-material inspection was performed as part of this documentation change. Treat unavailable logs and external configuration as unresolved, not passed.
