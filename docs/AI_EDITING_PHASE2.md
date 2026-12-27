# Director X — Phase 2: Offline analysis, Granite planning and timeline compilation

## Implemented Alpha integration

The Phase 2 path is wired through the Android MOLI host boundary:

1. `MoliMediaOrchestrator.analyzeAiEditSources(request)` validates the offline request, inspects local video metadata, dispatches bounded `SCENE` frame-difference analysis and five-minute-limited `BEAT` spectral-flux analysis through native MOLI, invokes the existing consent-gated MediaPipe reframe analyzer when ready, and invokes verified Whisper tiny.en transcription when ready.
2. Analysis output includes per-asset evidence, explicit warnings and an unavailable-signal list. The planner is never told that an unverified model ran.
3. `GraniteEditPlanDecoder.buildPrompt` supplies the user's intent, output requirements, stable asset IDs and analysis evidence to Granite 3.3 2B. It does not send source paths or raw URI values to the model.
4. The native MOLI registry exposes `GRANITE_EDIT`. The Android host worker invokes the llama.cpp CPU runtime only after MOLI's native memory admission accepts the worker's declared 2,200 MiB peak estimate.
5. llama.cpp constrains generation to a JSON-object grammar; `GraniteEditPlanDecoder.decode` converts model text to typed operations. Unknown operations, malformed values, invalid asset references, out-of-range timings, stale revisions and unsupported transitions are rejected. Generated captions are rejected unless their normalized text appears in verified Whisper transcript evidence.
6. `AiEditProjectDocumentCompiler` compiles validated clip, caption, transition and audio-gain operations into the existing canonical `ProjectDocument` representation. It rejects same-track overlap and returns warnings when the editor's volume ceiling requires gain limiting.
7. `MoliMediaOrchestrator.createAiEditDocument(project, request)` exposes the one-call analysis → Granite plan → ProjectDocument path.
8. `EditorViewModel` builds a validated source set from the active timeline, captures the authoritative project fingerprint, rejects projects changed during planning, and applies the compiled document only when the base revision is still current. Application is undoable, restores output canvas settings on undo/redo, rebuilds the playback timeline and persists through the normal project document/autosave coordinator.

## Granite model provisioning — current verified state

- Publisher/repository: IBM Granite, `ibm-granite/granite-3.3-2b-instruct-GGUF`.
- File: `granite-3.3-2b-instruct-Q4_K_M.gguf`.
- Immutable upstream revision: `5696108c96089f29893129f14ab5b1c66c32f3e2`.
- Exact publisher-reported size: `1,545,303,328` bytes.
- Verified SHA-256: `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`.
- The Alpha Git LFS pointer was read back after upload and matches the exact publisher digest and size. The isolated Granite repair workflow completed successfully (run #52136166245); its download step independently checked both values before upload.
- The prior intake LFS object with digest `787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10` is no longer the active Alpha payload.
- `GraniteEditModel.installFromUri` accepts only local `content://` or `file://` URIs, stages the complete file, enforces a 2,000,000,000-byte ceiling, verifies the pinned SHA-256 and atomically publishes it under app-private storage. The native runtime is CPU-only and uses a bounded 4,096-token context.
- The Granite prompt follows the model's role/end-of-text message structure. Native generation uses grammar-constrained JSON, a bounded llama.cpp batch size and a cancellation flag; Kotlin waits for the generation coroutine to finish before releasing the model mutex.
- MADAM registers Granite under `UNLOAD_LARGE_MODELS`. Memory-pressure release is asynchronous and serialized through the model mutex; the next admitted edit reloads the verified model on demand.

The 1.545 GB GGUF is not silently embedded in the base APK/AAB. The upstream repository declares Apache-2.0, but redistribution still requires a final review of the exact model card, base-model notices and applicable attribution obligations. The checksum proves artifact integrity, not runtime compatibility or legal clearance.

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

- Build and run the native llama.cpp target on the supported Android ABI/device matrix; validate actual Granite generation and the shipped GGUF chat template on representative low-memory and high-memory devices.
- Validate the exact Granite chat template and JSON reliability on-device, including grammar-constrained output and strict typed decoding. Automatic retry/repair is not implemented; failed generations return an explicit error for the user to retry.
- Exercise the live editor commit path on physical Android devices, including undo/redo of output canvas settings, autosave recovery and stale-result rejection.
- Validate MADAM-triggered unload/reload on physical devices and benchmark memory, thermals and latency.
- Complete the gated specialist-model provenance, licensing and runtime work before activating those signals.

Do not report Phase 2 as release-complete until these gates and the authorized Code Quality/device verification pass.
