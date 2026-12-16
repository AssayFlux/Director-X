> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

# Stage 1 — Core Reliability and Android Acceptance

**Current status:** PR #53/#54 source integration is merged; exact-SHA acceptance is **pending / blocked by current CI findings**.  
**Current Alpha:** `58c2a4643ca67d58848874231c112f057fab9566`  
**Integration:** PRs [#53](https://github.com/AssayFlux/Director-X/pull/53) and [#54](https://github.com/AssayFlux/Director-X/pull/54), merged 16 December 2026.

## What PR #54 corrected

- Forwarded the Boolean completion result from `createProjectFromImports`, matching the ViewModel's `(Boolean) -> Unit` contract.
- Restored retryable incoming-share failure state, visible retry affordance and a monotonically incremented retry token.
- Preserved stable share/project identity so retry after a successful commit opens the existing project rather than creating a duplicate.
- Preserved Alpha's durable pending-share record and existing document-import preview, commit and dismiss flows.
- Restored primary-clip behavior when a single-item multi-selection has no primary ID.
- Kept minimum accessibility hit targets for tool tabs and switches to a scrollable tab row when the pane cannot fit them.
- Corrected timeline keyframe gesture test synchronization to wait for actual clip selection.
- Reconciled overlap-sensitive source against newer Alpha behavior rather than copying historical Stage 1 files wholesale.

## Current exact-SHA verification

Alpha push run [49780454667](https://github.com/AssayFlux/Director-X/actions/runs/49780454667) targets the current SHA. At the latest audit:
- Firebase backend policy/type checks passed.
- The static job's repository/Python/release-metadata regression step failed; the precise diagnostic still needs inspection.
- JVM, QA APK, API 35, API 36 and API 37 jobs were in progress and their acceptance steps had not completed.

The callback compile failure in run [49776477407](https://github.com/AssayFlux/Director-X/actions/runs/49776477407) is historical and was addressed by PR #54. Do not report it as an open source defect unless a new exact-SHA log reproduces it.

## Remaining Stage 1 review and acceptance

- [ ] Inspect and fix the exact failing static repository-regression assertion on current Alpha.
- [ ] Complete JVM QA unit suite on the current exact SHA.
- [ ] Complete QA APK assembly and packaged native alignment.
- [ ] Complete static, supply-chain and lint checks.
- [ ] Complete API 35 instrumentation.
- [ ] Complete API 36 instrumentation.
- [ ] Complete API 37 managed-device acceptance and macrobenchmark gates.
- [ ] Verify incoming-share retry and exactly-once behavior across Activity recreation and process death.
- [ ] Verify editor/player lifecycle, accessibility targets, preview recovery and constrained-layout behavior on supported devices.
- [ ] Re-audit the seven overlap-sensitive files against current integrated source and record remaining deltas with tests.

## Completion rule

Stage 1 is not accepted until all required exact-SHA CI lanes pass and relevant lifecycle/device evidence is recorded. PR merge and source-level tests do not replace Android runtime acceptance. Do not weaken tests, disable gates or label a blocked suite as passed.
