# Stage 7 — Editor Reliability, Accessibility and Lifecycle Recovery

**Branch:** `stage-7/editor-reliability`
**Base:** `stage-6/release-readiness` at `7d30b233a08d3bdc6d86f7da441cff8b034ff82c`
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

- Accessibility smoke tests now scroll the timeline action rail fully into view before invoking Android touch-target validation. The 48dp threshold and validator remain enabled; no checks are suppressed.
- The keyframe gesture QA path scrolls its fixture clip into the viewport before selecting it. The 10-second state wait and keyframe assertions remain intact.
- The real-codec batch service-timeout test is marked `@RequiresDevice`, matching the existing single-export timeout test. Emulator codec failure before the injected timeout is not treated as a product failure; the physical-device test remains required.

## Existing safeguards confirmed during this work

- Autosave serialization and file reads already enforce the 25 MB UTF-8 payload ceiling before replacing the last-known-good recovery file.
- Editor cancellation and service cancellation already dispatch blocking Transformer teardown to `Dispatchers.IO`; source-contract tests enforce that dispatch. Delayed-shutdown and partial-file ownership still need device-level proof.

## Status

**In progress.** The current commits address test setup/viewport correctness and correctly classify a real-codec timeout test; they do not close the production accessibility, keyframe lifecycle, trim/undo, share-recovery or device-acceptance workstreams. The Stage 7 CI run must pass on one immutable SHA before this stage can be accepted. Stage 7 does not change Alpha, deploy Firebase, modify Play Console, publish an AAB or merge any prior stage.
