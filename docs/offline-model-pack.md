# Director X fully offline model-pack architecture

Status: architecture and release-gate specification; implementation is not yet complete.

## User requirement

Director X must not depend on a model host, cloud inference API, account, or network connection for its editing workflow. After the application and its model pack have been installed and verified locally, launch, media import, analysis, AI inference, timeline editing, preview, render, save, recovery, and export must work in airplane mode.

This does not mean Android, Gradle, Google Play, or a device can be provisioned without any initial transfer. The user must receive the app and model bytes through an installation medium (Play Store, local file transfer, USB, SD card, or a preloaded device).

## Delivery model

Maintain two compatible release artifacts:

1. **Google Play AAB**: the normal signed Play distribution. It may contain the models that fit the accepted Play package budget. Any Play-delivered asset pack is not described as zero-network provisioning; Play must deliver those bytes during installation/update.
2. **Offline sideload bundle**: a signed APK set plus a versioned model-pack archive and SHA-256 manifest. Transfer the bundle to the device by USB, SD card, local computer, or other user-controlled local media. Import/extract it locally. No model URL is required.

The offline bundle must not silently download missing files. If a required model is absent, report the missing model and request a local pack import. The app must never claim that a model is installed merely because its registry entry exists.

## Model pack contract

The archive should contain:
- `manifest.json` with schema version, app compatibility range, pack version, model IDs, immutable source revision, exact relative path, byte length, SHA-256, runtime format, tensor contract identifier, license identifier, and activation state;
- model payload files under stable, model-ID-scoped paths;
- exact model-weight license texts and attribution notices;
- a top-level checksum file.

Installer requirements:
- accept only a user-selected local `content://` document (Storage Access Framework); never accept arbitrary filesystem paths from external intents;
- reject path traversal, absolute paths, symlinks, duplicate entries, unexpected files, oversized entries, decompression bombs, unsupported schema versions, and incompatible app versions;
- stage under app-private storage, enforce declared and hard maximum byte counts, verify every file's size and SHA-256, validate the manifest and required runtime contract, then atomically publish the complete pack;
- preserve the previously active pack until the new pack is fully verified; support rollback and interrupted-install recovery;
- expose installed / missing / corrupt / incompatible / license-blocked / runtime-unavailable states per model;
- keep the install process cancellable and report progress without making the app unusable;
- never activate a model whose license gate or runtime compatibility gate is unresolved.

## Runtime and network policy

- Core editing and all locally provisioned AI features must have no network dependency.
- ModelDownloadManager's HTTP download path must not be the fallback for an offline-pack installation or for a feature advertised as ready offline.
- Optional services (billing, update checks, Firebase analytics/diagnostics, crash reporting) must be isolated from editing and must fail gracefully offline. Do not claim those services themselves work offline.
- Do not remove INTERNET permission blindly: optional services may still use it. Instead, test the complete core workflow with network access disabled and ensure no core code blocks on remote services.
- Model inference is local: ONNX Runtime, MediaPipe/TFLite, llama.cpp and Sherpa-ONNX are runtime dependencies as appropriate. FFmpeg remains the media decode/filter/encode/mux backend; it is not a model runtime.
- Do not load all weights simultaneously. Use a memory-aware model scheduler, serialized heavy inference where required, and unload/release sessions under memory pressure.

## Alpha audit snapshot (2026-12-27)

The Alpha branch head inspected for this audit was `90ced0a371ef6540775141397cc7e3c6ed75ea38`.

Observed repository implementation:
- `BundledModelAssets.kt` extracts a fixed allowlist of Whisper tiny.en, Selfie Segmenter, SAM 2.1, Kokoro, Piper, and Granite TTM-R2 assets into app-private storage. This is a partial in-APK extraction mechanism, not a general offline model-pack importer.
- `ModelDownloadManager.kt` contains an HTTPS download implementation and connectivity checks. This remains useful for explicitly online/optional flows but does not satisfy the requested self-contained provisioning path.
- `app/build.gradle.kts` has a generated bundled-assets copy task and includes its output directory in the Android assets source set. The preBuild dependency wiring and actual task execution must be verified in CI; do not infer it from the task declaration alone.
- `docs/models.md` currently says model catalogue weights must not be packaged, which conflicts with the Gradle packaging and BundledModelAssets implementation. Reconcile this documentation before release.
- The seven newly selected models (EfficientDet-Lite0 INT8, Pose Landmarker Lite, Silero VAD, YAMNet, SigLIP2 W8A16, multilingual Whisper Tiny, and Granite 3.3 2B Instruct Q4_K_M) were not found as integrated model assets/runtime registrations in the inspected Alpha code search. They must be treated as candidates, not integrated features.
- Granite TTM-R2 is a separate telemetry forecaster; it is not Granite 3.3 2B Instruct and must not be substituted for the AI Director language model.
- The current Android ONNX Runtime dependency is 1.28.0. The selected Qualcomm SigLIP2 export's documented runtime requirement must be reconciled and device-tested before enabling that model. Do not globally upgrade ORT without testing existing Whisper/SAM/other engines.
- A model's permissive source repository license is not enough. Review the exact weight artifact, tokenizer, vocabulary, voice, calibration files, and upstream notices separately.

## Model activation gates

| Selected model | Intended role | Runtime gate | Distribution / license gate |
|---|---|---|---|
| EfficientDet-Lite0 INT8 | Object detection | TFLite/MediaPipe adapter, input resize/normalization, labels, output parity, ABI/device tests | Pin exact artifact and verify model-weight license and notices |
| Pose Landmarker Lite | Pose/landmark detection | MediaPipe Tasks Vision task contract, delegate compatibility, landmark mapping and device tests | Pin exact task file and verify bundled model/metadata notices |
| Silero VAD | Voice activity detection | ONNX input sample rate, tensor names/shapes, chunk state, timestamps and cancellation | Pin exact ONNX artifact and license |
| YAMNet | Audio-event classification | TFLite input waveform/sample-rate contract, class map, windowing and event thresholds | Pin exact model and class-map license/notices |
| SigLIP2 W8A16 | Image/text embedding and semantic retrieval | Qualcomm ONNX ops, ORT/QNN provider/version, tokenizer/text encoder, image preprocessing, device/chipset acceptance | Pin both encoders/tokenizer/config; verify all artifacts' redistribution rights |
| Whisper multilingual Tiny | Multilingual ASR | Matching encoder/decoder, tokenizer, vocabulary, generation config, language/task tokens and timestamp parity | Do not mix tiny.en vocabulary or decoder assets with multilingual weights |
| Granite 3.3 2B Instruct Q4_K_M | AI Director reasoning/planning | llama.cpp Android JNI integration, Granite chat template, bounded context/output, JSON/tool-call validation, cancellation, memory/latency and device tests | Pin GGUF revision, tokenizer/chat template, model card and Apache-2.0 notices |

No row is considered production-ready until all runtime and distribution gates are evidenced by automated tests and physical-device acceptance.

## Existing unresolved model licensing gates

The repository's existing model documentation identifies MODNet and LaMa as having outstanding redistribution/commercial review. Do not put either into a redistributable offline pack until those reviews are closed in writing. Re-check the exact model-weight terms for every existing bundled model too; runtime-library licensing and model-weight licensing are separate.

## Required implementation sequence

1. Reconcile `docs/models.md`, Gradle asset-copy inputs, `BundledModelAssets`, and the capability registry so they describe the same actual artifacts.
2. Add a schema-versioned offline pack manifest and deterministic pack builder. The builder must fail if any required payload is absent, has the wrong digest/size, or lacks a cleared license record. It must not fetch bytes from the network.
3. Add a SAF-based, hardened, transactional local pack installer and per-model readiness registry.
4. Route offline features to local verified files only. Keep optional HTTP download paths explicitly separate and never silently invoke them from offline mode.
5. Integrate each newly selected model only after its runtime contract, preprocessing/postprocessing, checksum, license and physical-device tests are complete.
6. Add airplane-mode instrumentation coverage for cold start, model readiness, import, analysis, inference, editing, preview, project save/reopen, render and export.
7. Build and inspect both the Play AAB and offline sideload bundle. Record artifact sizes, checksums, ABI coverage, signing identity, and model inventory. Test installation and operation on clean devices with no network.

## Release acceptance checklist

- [ ] Every advertised offline capability has all required model/runtime files installed and verified locally.
- [ ] Offline pack import works from local storage with no network.
- [ ] Invalid, partial, malicious, corrupt, incompatible, and license-blocked packs fail closed.
- [ ] Interrupted import preserves the previous working pack.
- [ ] No core editing path attempts an HTTP request or waits for Firebase, billing, update, or telemetry services.
- [ ] Airplane-mode end-to-end tests pass on supported physical devices.
- [ ] Play AAB remains within current Play delivery constraints; offline sideload bundle is separately tested.
- [ ] Model and dependency notices are included and exact redistribution rights are approved.
- [ ] CI proves the pack builder is deterministic and that no undeclared model files enter release artifacts.

## Current completion status

This document records the audit and implementation contract. It does **not** claim that the offline pack installer, the seven new model integrations, the model licensing review, or physical-device acceptance have been completed. The binary weights must be present in the build workspace or repository's approved model-artifact source before a real offline pack can be built and checksum-verified.
