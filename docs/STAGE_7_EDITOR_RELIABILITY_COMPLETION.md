> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

> **Current status — 16 Dec 2026:** Stage 7 editor reliability source is integrated in Alpha through PRs #50–#52. Current Alpha verification is blocked by a Stage 1 Kotlin callback compile regression; exact-SHA JVM/API35/API36/API37 acceptance remains outstanding. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Stage 7 — Editor Reliability, Accessibility and Lifecycle Recovery

**Branch:** `stage-7/editor-reliability`
**Base:** `stage-6/release-readiness` at `75a8ff65594a7e109f9fccd480ae3590320ea27d`
**Design constraint:** Preserve the current Director X UI, theme, layout language and workflows. Fix measured defects at their source; do not redesign or weaken acceptance thresholds.

## Objective

Close the repository-controlled editor reliability findings intentionally deferred from the first release. Stage 7 is a code-and-device acceptance stage, not a documentation-only closure.

## Workstreams and acceptance

1. **Accessibility and responsive layout (issue #13)**
   - Keep every actionable semantics target at least 48dp on API 35, 36 and 37.
   - Cover RTL, pseudo-locales, high contrast, 200% and 300% font scales, phone and large-screen/desktop layouts.
   - Fix ancestor measurement/scroll/clip constraints; do not suppress checks or lower thresholds.
2. **Autosave and backup budget (issue #14)**
   - Preserve the existing UTF-8 autosave write/read byte guard and last-known-good rollback.
   - Measure aggregate database + autosave + profile backup payload; test restore and quota behavior.
3. **Non-blocking export cancellation (issue #15)**
   - Move Transformer termination waiting off UI/service callback threads.
   - Preserve a single terminal-state transition, output ownership, resume-partial semantics and cleanup ordering.
   - Prove a deliberately delayed termination does not block the main thread or delete a file still owned by a writer.
4. **Keyframe editor state (issue #16)**
   - Trace open/action routing, selected clip, curve composition, drag commit and close state.
   - Verify open/close/reopen and drag-then-close on API 35/36/37; assert keyframe value and exactly one undo entry.
5. **Trim, undo and import/relaunch (issue #17)**
   - Trace Media3 CompositionPlayer release/prepare lifecycle and ViewModel state publication.
   - Keep assertions; use explicit state synchronization rather than inflated timeouts.
   - Verify trim, undo/redo, archive/import, relaunch and persistence.
6. **Durable incoming share handoff (issue #20)**
   - Persist a bounded, idempotent pending-import transaction before asynchronous work.
   - Preserve URI grants where supported; resume after Activity recreation/process death.
   - Mark consumed only after durable import commit; prove exactly-once project creation.

## CI contract

- API 35, API 36 and API 37 are required; API 33/34 are excluded.
- JVM, backend, static/supply-chain, lint, QA packaging, native alignment and macrobenchmark checks remain enabled.
- No test may be weakened, skipped or reclassified as passed without evidence.
- The Stage 7 pull request targets Stage 6. It remains draft until all automated checks pass on one immutable commit and device acceptance evidence is attached.

## Implemented in the current branch

- Editor viewport sizing now uses the smaller of decor-root and app-window height. At font scales 150% and above it selects the scrollable editor layout, preventing the weighted preview from compressing timeline and tool controls. Unit tests cover 200%/300% text and constrained windows.
- The bottom tool-tab rail exposes a stable test scroll container. Keyframe QA scrolls the compact LazyRow to the off-screen More tab before activating keyframes; it no longer waits for an item that has not been composed.
- Keyframe and undo-history dismissal checks inspect the active editor root and use the editor's normal back-dismissal route only when a close tap has not committed the closed state.
- The autosave writer retains its 25 MB UTF-8 per-file guard and now also measures Room database/WAL + all autosave/backup files + stabilization profiles before promotion. A 20 MB safety budget is enforced; an over-budget write fails before rotating the last-known-good file.
- Stabilization-profile installation and export use the same aggregate budget check. The Privacy dashboard no longer promises that a scope selection alone guarantees staying below Android's 25 MB quota.
- Export cancellation already fences UI state immediately and performs the blocking Media3 termination fence on `Dispatchers.IO`. Added a delayed fake-port test proving the UI call returns before termination completes.
- Added an `AtomicFile`-backed pending incoming-share record in `noBackupFilesDir`, bounded to 64 KiB/64 URIs and restricted to URI-based VIEW/SEND/SEND_MULTIPLE actions. It stores a stable idempotency key and only supported intent fields.
- Incoming URI grants are attempted before provider parsing starts. The pending record is restored before launch-intent replay decisions, so a Recents relaunch after process death resumes the pending share instead of ignoring the original history intent.
- Media import consumes the record only after the project transaction is committed (or an existing idempotent project is found). Document import consumes it only after a successful commit or explicit dismissal. Failed imports retain the record for recovery.
- A second, different share cannot overwrite an active pending handoff: it is visibly rejected with an explanation. Re-sharing the same source retries the pending transaction with the same idempotency key. An unreadable share is reported rather than silently discarded.
- Added unit/source-contract tests for durable intent restoration, grant/commit ordering, aggregate backup budgeting, and delayed cancellation.

## Remaining implementation and acceptance

- API 35/36/37 CI must pass on one immutable Stage 7 head. The earlier API 35/36 reports showed 22dp clipped timeline action targets and keyframe tab timeouts; the new scroll-policy and LazyRow changes are the proposed root fixes, not yet accepted until rerun.
- API 37 high-contrast still had two 42dp-wide clipped targets in the editor. The next run must identify their semantics owners and fix the actual parent constraint if they persist.
- Complete the full keyframe drag/reopen/close lifecycle and assert exactly one undo entry after drag; complete trim/undo/redo/import/relaunch and real process-death share tests on devices.
- Verify aggregate backup measurement against a real database/WAL, multi-project autosaves and profile directory on device; database growth can still exceed the quota independently, so monitor the report and preserve explicit warning behavior.
- Complete delayed Transformer cancellation/output ownership with a real Media3 device run and physical-device codec timeout acceptance.
- Run the Android accessibility suite at 200%/300%, RTL/pseudo-locales, high contrast, phone and desktop window modes on API 35/36/37.
- The inherited Stage 6 production gate checks the upstream FFmpeg Actions run and exact AAR/POM artifact bytes. Its pinned run `44905134014` is 404, so production signing remains blocked until a retrievable promotion is supplied.

## CI contract

- API 35, API 36 and API 37 are required; API 33/34 are excluded.
- JVM, backend, static/supply-chain, lint, QA packaging, native alignment and macrobenchmark checks remain enabled.
- No test may be weakened, skipped or reclassified as passed without evidence.
- The Stage 7 pull request targets the latest Stage 6 branch head. It remains draft until all automated checks pass on one immutable commit and device acceptance evidence is attached.

## Status

**In progress.** The current commits address test setup/viewport correctness and correctly classify a real-codec timeout test; they do not close the production accessibility, keyframe lifecycle, trim/undo, share-recovery or device-acceptance workstreams. The Stage 7 CI run must pass on one immutable SHA before this stage can be accepted. Stage 7 does not change Alpha, deploy Firebase, modify Play Console, publish an AAB or merge any prior stage.
