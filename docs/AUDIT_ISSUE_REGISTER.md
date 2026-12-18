# Director X — Audit Issue Register

**Updated:** 18 December 2026  
**Branch:** `Alpha`  
**Audited SHA:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Canonical audit:** [Repository audit — 18 December 2026](REPOSITORY_AUDIT_2026-12-18.md)

This register tracks confirmed engineering findings from the audited rollback baseline. Historical issue records remain useful, but their state must be checked on GitHub before closure. Do not infer a fix from a merged change or a successful unrelated workflow.

## Current CI findings

| Area | Evidence | Required next action |
|---|---|---|
| JVM unit tests | Full CI run [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730) failed | Inspect failing test names/stack traces; fix and rerun exact SHA |
| API 35 instrumentation | Same run failed | Inspect device logcat and test reports; isolate test failure |
| API 36 instrumentation | Same run failed | Inspect device logcat and test reports; isolate test failure |
| API 37 managed device | Same run failed | Inspect managed-device output; isolate test failure |
| Native promotion provenance guard | Static/supply-chain job failed | Inspect exact guard output; confirm whether missing `actions: read` is the cause before changing permissions |
| Manual audit QA JVM | Run [50033856980](https://github.com/AssayFlux/Director-X/actions/runs/50033856980) failed QA JVM portion | Reconcile with full CI test failures and rerun |

## Confirmed source gaps

| Area | Finding on audited Alpha | Acceptance evidence needed |
|---|---|---|
| Timeline workspace | No overall vertical workspace resize/lock/persist/adaptive-preview system | UI tests for drag/slider/lock/persistence and preview reflow |
| Branding | New user PNG assets absent; watermark generator includes logo mark | Asset inventory, rendered launcher/splash/dashboard/settings/editor/watermark review |
| Manual audit | Non-blocking scanner configuration; branch-based checkout | Negative test proves findings fail workflow; dispatch SHA is checked out |
| Native symbols | No dedicated AAB symbol verification | Build artifact inspection and workflow assertion |

## Preserved baseline

FFmpeg native promotion remains pinned to run [50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752), with the successful production AAB workflow at [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292) on the audited Alpha SHA. Do not modify FFmpeg native AAR/POM, native lock, provenance, patches or source-offer records as part of unrelated work.

## Closure discipline

Close a finding only after the exact acceptance evidence is available on the current Alpha head. Record source SHA, workflow run, failing/passing test names, and relevant artifact. This document is an engineering register, not a security, licensing, signing or legal approval.
