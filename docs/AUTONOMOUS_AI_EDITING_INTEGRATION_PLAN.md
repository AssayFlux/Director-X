# Director X — Offline AI Editing Engineering Plan

**Target:** Alpha only  
**Product contract:** The user may ask Director X to perform an edit offline. AI analyses selected local media, proposes a constrained edit plan, applies it to the canonical editable project, prepares a preview, accepts natural-language revisions, and leaves the project available for manual editing. Export remains an explicit user-approved action.

## Product identity — SABNAM

**SABNAM** is the collective name for all automatic/offline AI-driven editing work in Director X. This plan defines its three engineering phases. Granite, MOLI, MADAM and each specialist model/worker retain their technical identities and ownership boundaries. See [SABNAM architecture](SABNAM.md).

## Ownership and safety contract

- **Granite 3.3 2B Instruct:** interprets the brief and emits structured edit-plan JSON. It does not mutate projects, access arbitrary files or execute commands.
- **MOLI:** validates allowlisted operations, schedules registered workers, forwards cancellation and lifecycle events, and rejects unsupported work.
- **MADAM:** provides memory admission, resource budgets, pressure response and cache/model lifecycle policy. Predictive forecasts are advisory; live admission remains authoritative.
- **Canonical ProjectDocument transaction layer:** owns all project mutations, stable identities, revision checks, undo/redo and persistence.
- **Media3/FFmpeg:** owns preview and media processing. Preview and export must share timeline/composition semantics.

## Current Alpha implementation

### Phase 1 — safe request, plan and execution foundation
**Source-engineering closeout: recorded complete on Alpha.** The following source foundations are present:
- Versioned AI edit request, plan, patch and session contracts.
- Local media URI validation, source fingerprints and project revision binding.
- Typed allowlisted operations and strict plan validation.
- MADAM resource admission and MOLI execution/cancellation integration.
- Canonical ProjectDocument compilation/application with undo and persistence integration.

**Deferred verification:** process-death fault injection across Room/autosave/journal boundaries; repeated stale-revision, undo/redo and interruption workloads; and physical-device confirmation of worker cancellation/resource release. These are not represented as passed.

### Phase 2 — offline analysis and editorial planning
**Source-engineering closeout: recorded complete on Alpha.** Implemented source foundations include:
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

**Remaining gates:** multilingual Whisper asset/runtime and transcription-quality acceptance; SigLIP2 remains intentionally disabled pending compatible ONNX Runtime/QNN provider and target-device qualification; specialist-model provenance/licensing; and on-device Granite grammar, latency, memory and thermal qualification. These do not justify advertising gated capabilities as ready.

### Phase 3 — preview, revision and manual takeover
**Source-engineering closeout: recorded complete on Alpha.** Implemented source foundations include:
- Applying AI edits to the canonical project and previewing that project.
- Project-revision-bound patches and stale-preview rejection.
- Undoable project updates and manual editing takeover.
- Export approval remains in the existing user-controlled export flow.

**Deferred verification:** full playback and measured A/V synchronization; preview/export parity; repeated revisions/manual takeover on long projects; process-death recovery; and memory/thermal acceptance. Bounded frame/audio probes remain structural preflight only.

## Repository-wide engineering priorities

1. Prevent unresolved Git LFS pointers from being packaged as model weights. CI checkout must fetch LFS objects; Gradle must reject pointer signatures.
2. Route remaining media operations through MOLI only where that improves admission, cancellation, progress or stable error handling. Direct typed NativeMediaBridge calls remain valid where they are already the correct boundary.
3. **Source wiring complete:** surface lifecycle progress and stable failure categories across export, Auto Edit/MOLI, proxy, noise analysis/reduction and metadata-sidecar export. Further additions require a concrete long-running user-facing operation; runtime callback delivery remains a verification gate.
4. Keep worker catalogue, runtime registration, Android host dispatch, model readiness and ABI readiness as separate reported states.
5. Keep all documentation synchronized with Alpha, the 22-entry MOLI catalogue and the SABNAM product identity; historical Gamma documents must be clearly labelled.

## Editor layout issues retained for verification

The latest user-reported editor issues are part of SABNAM's acceptance scope: (1) More panel blank bottom area/first-open layout settling; (2) excess top-bar spacing, distinguishing unintended duplicate padding from required Android safe insets; and (3) timeline resizing must resize the actual preview video to the maximum centred frame that fits the pane at the exact project aspect ratio, without crop/stretch. Source helper geometry and Compose animation are not proof of device resolution.

## Verification boundary

This plan records source-level engineering, not release acceptance. Builds, tests, CI review, emulator/device playback, export parity, long-form reliability, performance/thermal behavior and distribution checks belong to the separately authorized verification stage. Do not mark them complete without evidence.


### Cross-tool preview synchronization and codec boundary
The editor now observes a normalized render key derived from canonical tracks, tracked objects, export render configuration and project aspect ratio. Any render-affecting mutation schedules a debounced preview rebuild even if a tool callback omitted an explicit refresh. Timeline chrome-only changes are filtered out, and the existing generation gate prevents stale composition commits. Audio mixer effect add/remove/parameter changes also explicitly refresh preview. The preview path is Media3 CompositionPlayer decode/playback; export encoders are not invoked for ordinary editing actions. Transient decoder failures retain bounded recovery, while truly unsupported or malformed source media remains a compatibility issue that must be diagnosed rather than hidden. Device codec acceptance remains a verification gate.

Preview parity was extended so clip transitions are no longer omitted from preview mode, global transitions are carried through composition preparation and player-recovery rebuilds, and global transitions participate in the render-key observer. The shared global fade shader now renders white fades as white rather than reusing black-fade opacity. These changes remain unverified on device.
