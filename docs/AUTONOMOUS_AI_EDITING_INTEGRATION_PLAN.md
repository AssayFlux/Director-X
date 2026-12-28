# Director X — Offline AI Editing Engineering Plan

**Target:** Alpha only  
**Product contract:** The user may ask Director X to perform an edit offline. AI analyses selected local media, proposes a constrained edit plan, applies it to the canonical editable project, prepares a preview, accepts natural-language revisions, and leaves the project available for manual editing. Export remains an explicit user-approved action.

## Ownership and safety contract

- **Granite 3.3 2B Instruct:** interprets the brief and emits structured edit-plan JSON. It does not mutate projects, access arbitrary files or execute commands.
- **MOLI:** validates allowlisted operations, schedules registered workers, forwards cancellation and lifecycle events, and rejects unsupported work.
- **MADAM:** provides memory admission, resource budgets, pressure response and cache/model lifecycle policy. Predictive forecasts are advisory; live admission remains authoritative.
- **Canonical ProjectDocument transaction layer:** owns all project mutations, stable identities, revision checks, undo/redo and persistence.
- **Media3/FFmpeg:** owns preview and media processing. Preview and export must share timeline/composition semantics.

## Current Alpha implementation

### Phase 1 — safe request, plan and execution foundation
Implemented source foundations include:
- Versioned AI edit request, plan, patch and session contracts.
- Local media URI validation, source fingerprints and project revision binding.
- Typed allowlisted operations and strict plan validation.
- MADAM resource admission and MOLI execution/cancellation integration.
- Canonical ProjectDocument compilation/application with undo and persistence integration.

Remaining engineering:
- Make each stage transactional, with deterministic rollback/recovery when a worker, project commit or persistence step fails.
- Ensure every worker declares memory/scratch requirements and cancellation behavior; reject capabilities that cannot satisfy the current resource policy.
- Audit cancellation and resource ownership across every remaining worker adapter. The direct NativeMediaBridge cancellation path now waits for its native worker to finish before caller-owned resources can unwind; consolidate unused/duplicate job lifecycle APIs where they remain.
- Prove stale revision rejection, undo/redo and recovery under repeated edits in the later verification stage.

### Phase 2 — offline analysis and editorial planning
Implemented source foundations include:
- Local media analysis and structured analysis evidence.
- Scene-change sampling and spectral-flux beat/onset hints.
- Multilingual Whisper transcription with explicit language selection when the checksum-verified bundled encoder, decoder and tokenizer are installed and ready.
- Consent-gated smart-reframe analysis when its runtime is available.
- Granite structured plan decoding with operation allowlists and transcript-grounded captions.

The typed, validated operation vocabulary on Alpha is:
- `PlaceClip`
- `AddCaption`
- `SetAudioGain`
- `SetClipSpeed`
- `AddClipEffect`
- `SetClipTransform`
- `AddTransition`

These operations compile into the canonical editable `ProjectDocument`; they are not direct render commands. Speed-adjusted clip duration, overlap, transition adjacency, effect allowlists and transform bounds are validated before mutation. Preview and export consume the resulting project semantics.

Model inventory is not equivalent to active runtime inventory. Silero VAD, YAMNet, EfficientDet-Lite0 INT8 and Pose Landmarker Lite have concrete Android inference adapters, checksum-pinned assets, MOLI host dispatch/native admission, MADAM lifecycle release and AI-edit evidence connections. EfficientDet and Pose are guarded by MediaPipe consent version 2. Multilingual Whisper is now the active VOX ASR path: the encoder and decoder are pinned repository assets, and the Gradle asset-preparation task fetches the tokenizer from the same immutable upstream revision with pinned byte-count/SHA-256 verification. BundledModelAssets verifies the installed three-file pack; language/task prompt tokens and multilingual timestamp offsets are wired through the decoder and explicit language selection is passed through MOLI. No runtime model download is required after installation. CI, multilingual quality and device acceptance remain open. SigLIP2 W8A16 remains blocked because its required QNN/ONNX Runtime provider stack is not integrated and its target-device path is not accepted. Granite 3.3 2B runtime code exists and the exact IBM publisher GGUF is provisioned in Alpha LFS at immutable revision `5696108c96089f29893129f14ab5b1c66c32f3e2`, SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`, size 1,545,303,328 bytes. Granite import/runtime/device acceptance and redistribution review remain separate gates. Granite TTM-R2 remains a distinct MADAM memory-forecast model.

Remaining engineering:
- Finish the deferred verification of multilingual Whisper's tokenizer, special-token suppression, language/task prompt IDs, timestamp alignment and multilingual transcription quality. Do not advertise VOX as ready until the installed bundled model pack passes its checksum and runtime checks.
- Keep SigLIP2 disabled until its runtime/provider versions, model packaging and target-device acceptance are compatible; do not register it as available from asset presence alone.
- Continue hardening the native/Kotlin text boundary: MOLI JSON and Granite prompts/results now use explicit standard UTF-8 conversion rather than JNI Modified UTF-8 APIs.
- Extend analysis only when a concrete specialist adapter and grounded evidence contract exist.
- Keep all model-produced captions grounded in verified source evidence.

### Phase 3 — preview, revision and manual takeover
Implemented source foundations include:
- Applying AI edits to the canonical project and previewing that project.
- Project-revision-bound patches and stale-preview rejection.
- Undoable project updates and manual editing takeover.
- Export approval remains in the existing user-controlled export flow.

Remaining engineering:
- Extend deterministic recovery across apply → persist → preview → revision. AI apply now waits for preview composition commit and persistence status; a failed save remains visible as dirty state and does not discard the in-memory editable project.
- Continue expanding preview validation beyond bounded multi-point, scaled frame probes; add full playback and measured A/V synchronization during verification.
- Add measured full-timeline A/V synchronization and preview/export parity checks in the verification stage.
- Exercise repeated natural-language revisions, manual takeover and recovery on long projects.

## Repository-wide engineering priorities

1. Prevent unresolved Git LFS pointers from being packaged as model weights. CI checkout must fetch LFS objects; Gradle must reject pointer signatures.
2. Route remaining media operations through MOLI only where that improves admission, cancellation, progress or stable error handling. Direct typed NativeMediaBridge calls remain valid where they are already the correct boundary.
3. Surface lifecycle progress to the editor and map native failures to stable user-actionable error categories.
4. Keep worker catalogue, runtime registration, Android host dispatch, model readiness and ABI readiness as separate reported states.
5. Reconcile documentation to the current Alpha branch and actual worker inventory; remove obsolete Gamma-only claims and links to nonexistent phase documents.

## Verification boundary

This plan records source-level engineering, not release acceptance. Builds, tests, CI review, emulator/device playback, export parity, long-form reliability, performance/thermal behavior and distribution checks belong to the separately authorized verification stage. Do not mark them complete without evidence.
