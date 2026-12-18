# Director X — Agent and Contributor Rules

> **Current repository baseline (18 December 2026):** Active integration branch: `Alpha`. Current verified documentation head before this rules refresh: `568d7ebe794830a667193bc3e01608ff2995b9a9`. Audited application/source baseline: `06ed7835a661910e31d79e44b49d433be66dc2fe`. The commits between those SHAs are documentation-only. Read [the current project baseline](docs/CURRENT_PROJECT_BASELINE.md), [engineering status](docs/ENGINEERING_STATUS.md), [the repository audit](docs/REPOSITORY_AUDIT_2026-12-18.md), and [the implementation master plan](docs/IMPLEMENTATION_MASTER_PLAN.md) before making changes.

These rules are mandatory. If a task conflicts with a preservation rule, stop and ask the repository owner for explicit authorization naming the exact protected files and intended operation. A broad request such as “clean up”, “upgrade everything”, or “make CI green” does not override protected scope.

## 1. Project identity and source of truth

- Repository: `AssayFlux/Director-X` (hyphenated). Do not confuse it with the separate `AssayFlux/DirectorX` repository.
- Active integration branch: `Alpha`. Do not invent or assume a `Beta` branch or treat historical Beta documents as current instructions.
- Android application ID and namespace: `com.directorx.editor`. Never change the application ID as routine cleanup; it requires an explicit migration and release-owner decision.
- Android-first non-linear video editor. Main app module: `:app`; baseline-profile module: `:baselineprofile`.
- Stack includes Kotlin, Jetpack Compose, Gradle Kotlin DSL, Android Gradle Plugin, Hilt and KSP. Verify actual checked-in versions before relying on remembered values.
- Current code, build configuration, tests, workflow definitions and exact commit history outrank stale prose. When they disagree, report the discrepancy and update only authorized documentation after establishing the actual state.

## 2. Mandatory preservation rules

### 2.1 FFmpeg native baseline — preserve exactly

FFmpeg is a specifically protected subsystem. Unrelated feature, documentation, cleanup, workflow, branding, CI or dependency work must not modify, regenerate, replace, delete, rename, reformat or “upgrade” any FFmpeg/native-promotion material.

Preserve byte-for-byte and keep their current paths and history, including (not limited to):

- `third_party/ffmpeg-kit-next/` AAR and POM artifacts;
- `native-lock.json`, `native-build-provenance.json`, provenance verification scripts and tests;
- all FFmpeg patches, source tags, source-offer records and redistribution/source-package artifacts;
- FFmpeg build, merge, verify and promotion scripts;
- FFmpeg-specific GitHub Actions workflows and their artifact/retention/promotion behavior;
- FFmpeg engine integration, codec selection, native arguments, tests and instrumentation;
- FFmpeg dependency coordinates, checksums, ABI contents, NDK/build inputs and pinned versions.

The recorded native reference is workflow run [50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752), source commit `e9021ffb9fc71d2ee859228448f2af2036123ed6`, FFmpegKitNext 9.0.2 and NDK 27.3.13750724. This is a preservation reference, not permission to rebuild or replace the artifacts.

Before and after every authorized repository change, inspect the changed-path list and confirm that no FFmpeg-protected path changed. If a requested task appears to require FFmpeg changes, stop and obtain separate, explicit owner authorization for that exact FFmpeg scope. Never “fix” an FFmpeg workflow by silently changing native artifacts or promotion policy.

### 2.2 Licence, legal, security and certificate/signing scope — do not touch

Unless the owner separately authorizes the exact paths and operation, do not edit, create, delete, rename, move, regenerate, normalize, reformat or replace:

- licence texts/status, legal notices, acknowledgments, attribution, model/weight licence records or upstream notices;
- security policies, threat models, security documentation, security configuration, security controls or security tests;
- certificates, public certificate files, certificate records, signing identity records, keystores, private/public key material, signing configuration or release-signing records.

This prohibition includes documentation that appears stale. Do not “refresh” protected records, and do not change references inside protected files. When ordinary documentation needs to refer to a protected record, link to it without editing it. Never print, copy, expose or commit secrets or private key material.

### 2.3 Other compatibility and user-data protections

- Preserve application ID, package/namespace, database schema compatibility, migrations, persisted user projects, media references and archive compatibility unless explicitly requested and migration-tested.
- Preserve existing features and user-facing behavior. Do not remove functionality, weaken validation, suppress errors or bypass entitlement/security/provenance boundaries to make a build pass.
- Do not overwrite user work, force-push, rewrite shared history or delete historical evidence without explicit authorization and reference/retention analysis.
- Do not add credentials, secrets, local machine paths, private certificates or generated machine-specific files.

## 3. Branch, authorization and change control

- First read the current `Alpha` ref and record its exact HEAD SHA. Re-check before writing; never assume a previously observed head is still current.
- Follow the owner's explicit target-branch instruction. If the owner directs implementation/documentation directly on `Alpha`, make only the authorized, narrowly scoped changes there. Otherwise use a focused branch and reviewed PR.
- Never move `Alpha` backwards, reset it to an old workflow run, force-update it, or perform a broad rollback unless the owner explicitly authorizes that exact operation.
- Keep each task focused. Separate unrelated source, workflow, branding, documentation and release changes.
- Inspect the full diff before committing. Commit only intended paths with a descriptive message.
- For every completion report, state branch, base SHA, resulting commit SHA, changed paths, protected-path verification, tests actually run, workflow links/status and remaining unknowns.
- Never claim a commit, test, deployment, build, release or verification succeeded unless the corresponding tool/result provides evidence.

## 4. Required audit-before-edit workflow

1. Read this file and the task-relevant current plan/status documents.
2. Inspect current branch/ref and exact HEAD SHA.
3. Inventory target files and their references, callers, tests, generated status and history.
4. Read the implementation and tests that own the behavior; inspect related workflow definitions and recent CI evidence where relevant.
5. State the intended scope, preservation boundary, risks and acceptance checks.
6. Make the smallest complete change. Do not perform opportunistic cleanup.
7. Inspect the full diff, changed paths, whitespace, references, generated artifacts and protected paths.
8. Run focused tests first, then the relevant required gates. Re-check exact HEAD and verify the resulting commit and workflow evidence.

Never edit first and investigate later.

## 5. Build, test and CI discipline

- Use the checked-in Gradle wrapper (`./gradlew`), not a system Gradle.
- QA JVM tests: `./gradlew --no-daemon :app:testQaUnitTest`.
- API 35 instrumentation: `./gradlew --no-daemon :app:connectedQaAndroidTest` on the configured API 35 Google APIs x86_64 emulator.
- API 37 managed-device suite: `python3 scripts/run_api37_qa.py --timeout-seconds 3300 --report-dir app/build/reports/connected-qa`. It invokes `:app:directorXApi37QaAndroidTest`, requires JDK 21 and classifies JUnit XML against the expected-test manifest.
- QA APK assembly: `./gradlew --no-daemon :app:verifyFfmpegKitAar :app:assembleQa`.
- Inspect `.github/workflows/android-full-ci.yml` and `.github/workflows/code-quality.yml` for current required gates; verify workflow names and commands before use.
- Keep API 35, API 36 and API 37 acceptance distinct. Do not merge, disable, skip, filter, weaken or relabel failing gates to obtain a green result.
- For each failure, inspect the exact commit's failing job, step, logs, JUnit XML, device output and artifacts. Separate product defects from emulator, infrastructure, network and evidence failures.
- Treat `continue-on-error`, forced-zero exit codes, ignored scanner findings and optional jobs as potential enforcement gaps; do not infer a root cause without logs.
- A successful AAB packaging run does not prove full CI, instrumentation, device acceptance, native debug-symbol completeness, Play readiness or release approval.
- Do not deploy Firebase, change Play Console settings, publish a release or activate paid functionality without explicit authorization and owner-controlled evidence.

## 6. Android and product implementation rules

- Confirm current `compileSdk`, `targetSdk`, `minSdk`, AGP, Kotlin, NDK and dependency versions from the checked-in build files before relying on documented values.
- Test API 35/36/37 as separate environments. Inspect permissions, media/codec behavior, scoped storage, foreground services, window insets, lifecycle and emulator limitations against observed evidence.
- Keep UI, state, persistence, engine and backend boundaries consistent with the existing architecture. Prefer existing abstractions over parallel implementations.
- Keep user consent, privacy, data minimization, fail-closed entitlements and secure backend authority intact.
- Add focused regression tests for behavior changes. Test cancellation, failure, recovery, resource bounds, process death and output correctness where applicable.
- Do not claim AI/model features are usable merely because a class, registry entry or UI control exists. Verify model availability, runtime path, rights review, download integrity, device resource bounds and preview/export behavior.

## 7. Documentation rules

- Treat documentation as an auditable interface to the repository: accurate, linked, dated where appropriate, and explicit about evidence.
- Before rewriting a document, verify its claims against current source, tests, workflows, repository refs and CI evidence.
- Label statements accurately as **implemented**, **verified**, **partially implemented**, **planned**, **blocked**, **historical** or **unverified**.
- Keep source baseline SHA distinct from current branch HEAD. Documentation-only commits do not change the audited source baseline; later source commits invalidate stale source claims until re-audited.
- Never change an old report's date or rewrite historical outcomes to make it appear current. Create a new dated audit when new evidence is collected.
- Check inbound/outbound links, tracked-file tests, workflow references, scripts and documentation indexes before renaming or removing a document.
- Do not delete historical reports merely because they are old; preserve evidence and references unless retention is explicitly approved.
- Keep protected licence/security/certificate/signing records and FFmpeg native-promotion documentation/artifacts untouched. Ordinary docs may link to them but must not revise their content.
- Avoid duplicate sources of truth. Maintain a concise current baseline, current status, issue register, detailed dated audit and ordered implementation plan, with clear ownership of each.
- Do not describe a planned task as complete, a source implementation as accepted, or a successful package build as release-ready.

## 8. Stage map and completion evidence

The stages below are workstreams, not proof of completion. Read each stage record and inspect current source before acting. A stage is accepted only when its required implementation, tests, documentation and evidence exist on the same exact candidate SHA.

1. **Core reliability:** share/import durability, retry/idempotency, Activity/process-death recovery, editor/player lifecycle, accessibility, navigation and preview reliability.
2. **AI engine integration:** supported segmentation/matting engines through the existing registry/model manager/DI architecture; verify model source, checksum, runtime, rights and device bounds. Do not introduce C++/JNI or Rust/JNI as requirements without measured justification and owner approval.
3. **Capability completion:** connect each exposed capability end-to-end across UI, state, engine, download, persistence and export; test cancellation, failure and output correctness.
4. **Professional editing/interoperability:** OTIO round trips, batch export/recovery, C2PA signing/binding and independent verification; draft metadata is not signed-output acceptance.
5. **Billing/security:** Play Billing lifecycle, deployed Firebase rules/RTDN, server-authoritative entitlements and account lifecycle. Protected security records remain outside general edits.
6. **Release readiness/privacy/compliance:** exact-build SDK/manifest/network review, owner-controlled declarations and required supply-chain evidence. Protected legal/security/signing records are not part of routine changes.
7. **Editor reliability/release acceptance:** lifecycle/accessibility/device coverage, signed production AAB, bundle-derived APK checks, 16 KB alignment, install/upgrade, import/save/preview/export and owner release approval.

## 9. Completion report template

Every implementation or documentation task report must include:

- **Branch and exact base/result SHA**
- **Scope completed** and exact changed paths
- **Preservation audit:** explicit confirmation that protected FFmpeg and licence/legal/security/certificate/signing/key paths were unchanged
- **Validation:** exact commands, workflow run URLs, statuses and artifacts actually inspected
- **Not verified / remaining risks**
- **Release impact:** state whether release status changed; never change it without complete evidence

If any required verification could not be performed, say so plainly. Do not substitute confidence, source presence or a historical green run for evidence.
