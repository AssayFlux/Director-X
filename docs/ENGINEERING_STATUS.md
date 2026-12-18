# Director X — Engineering Status

**Updated:** 18 December 2026  
**Integration branch:** `Alpha`  
**Audited source:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Decision:** **NO-GO for production release**

This status is for the exact Alpha rollback source baseline, not a claim that the current branch HEAD is still that SHA. Subsequent documentation-only commits do not change the audited application/source state. Re-audit source and CI evidence after any source or workflow commit before treating this status as current. The [18 December repository audit](REPOSITORY_AUDIT_2026-12-18.md) is the canonical detailed source/CI review. No Beta branch is assumed.

## Verified build evidence

- Production AAB workflow [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292) completed successfully on the audited Alpha commit.
- Full Android verification [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730) failed overall: Firebase backend checks and QA APK/native alignment passed; JVM tests, API 35, API 36, API 37 and static/supply-chain failed.
- Manual deep-code audit [50033856980](https://github.com/AssayFlux/Director-X/actions/runs/50033856980) passed its repository-wide source/hygiene job but failed its QA JVM test portion.
- FFmpeg native baseline remains the earlier successful run [50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752). Preserve its pinned native artifacts and provenance records.

A successful AAB workflow is not a substitute for the full test matrix or release acceptance.

## Current source findings

| Area | State on audited Alpha |
|---|---|
| Timeline workspace resize | Overall vertical workspace drag-resize, lock control, persisted height and adaptive preview behavior are absent; individual track-row sizing is separate. |
| Branding | Newer requested PNG assets are absent; requested wordmark-only watermark is not satisfied by the baseline generator. |
| Manual deep audit | Exists, but scanner errors are non-blocking and checkout is branch-based rather than dispatch-SHA-pinned. |
| Native debug symbols | No dedicated AAB symbol-packaging verification was found. |
| FFmpeg | Pinned native baseline must remain unchanged. |

## Immediate acceptance work

1. Diagnose the exact JVM unit-test failures.
2. Diagnose API 35, API 36 and API 37 instrumentation failures independently.
3. Inspect the native provenance guard log before changing permissions or workflow logic.
4. Make security/static scanners enforceable and pin manual audit checkout to the exact dispatched SHA.
5. Add explicit native debug-symbol verification for the AAB.
6. Implement and test the approved timeline workspace resizing/adaptive-preview behavior.
7. Complete branding asset placement and remove the watermark mark while retaining the wordmark.

## Release discipline

Do not call Alpha release-ready until the exact candidate SHA passes the required CI/device matrix and the owner-controlled deployment/store/release checks are evidenced. Pending, skipped, failed or unrelated successful jobs are not passes.

## Scope and audit limitations

This is repository/CI evidence, not a fresh local Gradle build or device test. Failure root causes for JVM and instrumentation jobs remain unconfirmed until their logs are inspected. See [the full audit](REPOSITORY_AUDIT_2026-12-18.md).
