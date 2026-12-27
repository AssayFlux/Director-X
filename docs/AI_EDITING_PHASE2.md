# Director X — Phase 2: Offline analysis, Granite planning and timeline compilation

## Implemented Alpha integration

The Phase 2 path is wired through the Android MOLI host boundary:

1. `MoliMediaOrchestrator.analyzeAiEditSources(request)` validates the offline request, inspects local video metadata, dispatches bounded `SCENE` frame-difference analysis and five-minute-limited `BEAT` spectral-flux analysis through native MOLI, invokes the existing consent-gated MediaPipe reframe analyzer when ready, and invokes verified Whisper tiny.en transcription when ready. `SCENE` downsamples during decode on API 27+ and both analysis workers declare 256 MiB admission estimates.
2. Analysis output includes per-asset evidence, explicit warnings and an unavailable-signal list. The model is never told that an unverified model ran.
3. `GraniteEditPlanDecoder.buildPrompt` supplies the user's intent, output requirements, stable asset IDs and analysis evidence to Granite 3.3 2B. It does not send source paths or raw URI values to the model.
4. The native MOLI registry exposes `GRANITE_EDIT`. The Android host worker invokes the llama.cpp CPU runtime only after MOLI's native memory admission accepts the worker's declared 2,200 MiB peak estimate.
5. llama.cpp constrains generation to a JSON-object grammar; `GraniteEditPlanDecoder.decode` then converts model text to typed operations. Unknown operations, malformed values, invalid asset references, out-of-range timings, stale revisions and unsupported transitions are rejected. Generated captions are additionally rejected unless their normalized text appears in verified Whisper transcript evidence.
6. `AiEditProjectDocumentCompiler` compiles validated clip, caption, transition and audio-gain operations into the existing canonical `ProjectDocument` representation. It rejects same-track overlap and returns warnings when the editor's volume ceiling requires gain limiting.
7. `MoliMediaOrchestrator.createAiEditDocument(project, request)` exposes the one-call analysis → Granite plan → ProjectDocument path.
8. `EditorViewModel.buildAiEditRequest(prompt, output)` builds a validated source set from the active timeline and captures the authoritative project fingerprint. Existing media-manifest quick fingerprints are preferred; a deterministic URI/duration/size identity is used only for legacy assets without a quick fingerprint.
9. `EditorViewModel.createAiEditDocument(request)` rejects a project that changed before/during planning. `applyAiEditDocument(compiled, expectedProjectRevision)` validates the canonical envelope and atomically swaps the timeline into the live editor state only if the revision is still current. It records undo, restores output canvas settings with undo/redo, rebuilds the playback timeline, and persists through the normal project document/autosave coordinator.

## Granite model provisioning

The staged repository Granite GGUF is 1,545,303,328 bytes with SHA-256:

`787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10`

The official IBM file page reports SHA-256:

`ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`

Import it through `MoliMediaOrchestrator.installGraniteEditModel(uri)`. The installer accepts only local `content://` or `file://` URIs, stages the complete file, enforces a 2,000,000,000-byte safety ceiling, verifies the upstream SHA-256 and atomically publishes it under app-private storage. The native runtime is CPU-only and uses a bounded 4,096-token context. The prompt now follows Granite 3.3's role/end-of-text message structure, its special tokens are parsed by the native tokenizer, prompt prefill is split into 512-token batches to match llama.cpp's configured batch size, and coroutine cancellation signals the native token loop and waits for it to stop before releasing the model mutex. The old staged repository GGUF was intentionally rejected because its digest differed from the official upstream digest; the repository LFS payload has now been replaced with the verified official bytes. The selected official file is pinned to immutable IBM revision `5696108c96089f29893129f14ab5b1c66c32f3e2` and exact upstream size 1,545,303,328 bytes. The isolated `repair-granite-model.yml` workflow downloaded that immutable URL, checked the exact size and SHA-256, wrote a provenance sidecar, and pushed the replacement through Git LFS directly to Alpha. Workflow run #2 succeeded; the current Alpha pointer was read back and matches the publisher digest and exact size. The previous intake-only object is no longer the active repository payload. Release the native model with `releaseGraniteEditModel()` when the app is under memory pressure.

The 1.545 GB model is **not silently embedded in the base APK/AAB**. The official IBM GGUF repository lists this model family under Apache-2.0, but the current official Q4_K_M file SHA-256 (`ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`) differs from the staged LFS object SHA-256 (`787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10`). The staged repository LFS payload does not match the upstream file and is not accepted by the Android importer. The importer now pins the upstream SHA-256, so users must import bytes matching the official file digest; the staged payload remains intake-only and must not be redistributed. The upstream file is referenced by the official repository URL, while the content digest—not a mutable branch name—is the integrity pin.

MADAM now registers Granite under `UNLOAD_LARGE_MODELS`. When the app is backgrounded or Android reports critical/background memory pressure, the trim dispatcher schedules a serialized asynchronous release through the same model mutex; it does not block Android's trim callback or race an in-flight inference. The next admitted edit reloads the verified model on demand.

## Explicitly not activated

The additional intake catalogue is not equivalent to a verified runtime. The following remain gated until upstream source/revision, weight licence, sidecars/tensor contracts, runtime compatibility and device acceptance are recorded:

- Silero VAD ONNX
- YAMNet audio-event model
- EfficientDet-Lite0
- Pose Landmarker Lite
- SigLIP2 W8A16 archive
- Multilingual Whisper encoder/decoder

The current analysis path uses the existing Whisper tiny.en model (English-only), consent-gated MediaPipe reframe capability, bounded scene-change sampling and spectral-flux beat/onset DSP. It does not claim multilingual transcription, YAMNet classification, Silero speech segmentation, EfficientDet object detection, pose analysis or SigLIP semantic retrieval.

## Remaining Phase 2 exit gates

- Build and run the native llama.cpp target on the supported Android ABI/device matrix, then validate actual Granite generation and the shipped GGUF chat template on representative low-memory and high-memory devices.
- Validate the exact Granite GGUF chat template and JSON reliability on-device, including the new grammar-constrained output and strict typed decoder. Automatic retry/repair is not implemented; failed generations return an explicit error for the user to retry.
- Exercise the new live editor commit path on physical Android devices, including undo/redo of output canvas settings, autosave recovery, and stale-result rejection.
- Validate MADAM-triggered unload/reload on physical devices and benchmark memory, thermals and latency.
- Complete the gated specialist-model provenance/licence/runtime work before activating those signals.

Do not report Phase 2 as release-complete until those gates and Code Quality/device tests pass.
