# SABNAM — AI-assisted editing

## 1. Product definition

**SABNAM** is Director X's user-facing AI-assisted editing workflow. It edits existing user-selected footage and project material; it is not a text-to-video generator. It must behave as a careful assistant editor: propose meaningful changes, preserve editability, explain the result and allow the user to revise or take over manually.

SABNAM is an umbrella workflow. It does not rename or replace the individual models, workers, MOLI or MADAM.

## 2. Component responsibilities

| Component | Responsibility |
|---|---|
| Granite 3.3 2B Instruct | Optional local language planner; interprets briefs and emits constrained structured plans only when exact weights, runtime and device gates pass |
| Specialist models | Produce bounded perception evidence such as speech, scene, object, pose or segmentation results when available |
| MOLI | Validate, schedule and execute approved typed worker operations |
| MADAM | Enforce memory/resource admission and pressure policies |
| Canonical ProjectDocument / EditorViewModel | Authoritative project state, revision checks, atomic edits, undo/redo and persistence |
| Media3 and media backends | Android composition playback; export/media backend depends on the selected build. Direct FFmpeg/libav JNI promotion remains gated until pinned ABI libraries and headers are available. |

## 3. Safe editing lifecycle

1. **Brief:** capture goal, duration, aspect ratio, target platform and creative constraints.
2. **Scope:** identify the project and exact user-selected source assets. Do not search arbitrary device storage.
3. **Analyze:** run only available, consented and resource-admitted analysis. Attach source identity, timestamps and confidence to evidence.
4. **Plan:** produce versioned typed operations. Validate schema, ranges, source references, supported operations and resource estimates.
5. **Review:** show the proposed changes and meaningful explanation before committing.
6. **Apply:** re-check project revision and source fingerprints, then commit atomically through the canonical editor transaction.
7. **Preview:** prepare the composition for the exact committed revision. Reject stale asynchronous results.
8. **Revise:** apply further natural-language changes as new revision-bound patches.
9. **Manual takeover:** all applied edits remain ordinary editable project state and participate in undo/redo.
10. **Export:** only the existing explicit user-approved export flow may start rendering.

## 4. Non-negotiable safety rules

- No arbitrary shell commands, raw FFmpeg arguments, native symbols or unrestricted filesystem paths from model output.
- No silent project mutation, silent export or hidden destructive operation.
- No applying a plan against a changed project revision.
- No trusting model output as evidence that an operation succeeded.
- No claim that an unavailable model is active because its file exists in the repository.
- No loss of manual editability after AI application.
- No bypass of MADAM resource admission or app permissions.

## 5. Planner/runtime truth

The repository contains Granite-related model assets and integration code, but readiness must be assessed by exact build variant, model payload, tokenizer/template, linked inference runtime, memory profile and device tests. The presence of an Android JNI contract is not proof that the complete model can load and generate on a target phone.

SAGE deterministic planning and Granite language-model inference are separate capabilities. Granite TTM-R2 is a memory/resource forecaster, not the SABNAM chat/planning model.

## 6. Acceptance criteria

- Structured plans pass strict schema and semantic validation.
- Operations are idempotent or safely deduplicated.
- Every source-bound operation records identity and revision.
- Stale plan/preview results are rejected.
- Commit and undo/redo preserve project invariants.
- Manual tools see the same committed state immediately.
- Cancellation and failure leave no partial project mutation or leaked resources.
- Export starts only after explicit user approval.
- Tests cover malformed output, stale revisions, missing media, low memory, cancellation, process death and persistence recovery.
