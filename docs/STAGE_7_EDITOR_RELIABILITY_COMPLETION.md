# Stage 7 — Editor Reliability, Accessibility and Lifecycle Recovery

**Branch:** `stage-7/editor-reliability`
**Base:** `stage-6/release-readiness` at `eb436f63fae4c2863f64a8082f4b855978e15f99`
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

## Status

**In progress.** This initial branch establishes the acceptance contract and CI isolation. Each workstream remains open until its code, regression tests and API-matrix evidence are committed. Stage 7 does not change Alpha, deploy Firebase, modify Play Console, publish an AAB or merge any prior stage.
