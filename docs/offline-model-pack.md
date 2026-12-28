# Director X complete offline model distribution

> **Current Alpha implementation note — 28 December 2026:** This document remains the target architecture and release-gate specification, not a description of the current package. The current Android APK/AAB source bundle contains the 17 payload files listed in [model asset integration](model-assets-integration.md). Other models remain optional downloads or gated candidates. Do not interpret the target phrase “all selected models” as evidence that every catalogue entry is currently bundled, legally cleared or device-accepted.

Status: target architecture and release-gate specification. This document is not evidence that the installer, model integrations, or device acceptance are complete.

## Product decision

The user has explicitly chosen to include **all selected AI models and all existing models whose exact weight artifacts are legally cleared for redistribution** in the Director X distribution, even if the installation is several gigabytes. Do not optimise for a small download by silently omitting models or requiring users to fetch models from external hosts.

The app must operate without a network connection after installation/provisioning. Model inference, media import, analysis, editing, preview, project save/recovery, render and export must be local. No cloud inference, model-host dependency, account requirement, or network fallback is permitted for core features.

"All models" does not override licensing. Models with unresolved redistribution/commercial rights must remain blocked from the public distribution until written clearance is recorded. The current documented MODNet and LaMa gates remain blockers. Any other model with a research-only, non-commercial, voice/data, or unclear weight license must be handled the same way.

## Delivery targets

Produce both:

1. **Google Play AAB**: include all legally cleared model assets using install-time delivery, split into multiple asset packs when necessary. Install-time packs are available at launch after Google Play has delivered them. A first Play installation/update still requires Google Play to transfer the app and assets; do not promise an install from Play with no initial network. Once installation completes, all included model features must work in airplane mode.
2. **Complete offline sideload distribution**: a signed, device-compatible APK set plus all model packs and a manifest, delivered together as one release bundle (or a clearly versioned set of files). Users transfer it by USB, SD card or local computer and install/import locally. No external model URL is required. Do not distribute a partial set of split APKs; use bundletool to create a complete APK set for the target device or supported universal install artifact.

The offline sideload distribution is the path for a user who wants to install Director X without internet access at all. Play delivery and local sideload delivery must use the same model manifest, hashes, runtime contracts and capability registry.

## Google Play size planning

Google Play's current published limits are based on compressed download size. The current documentation lists up to 500 MB for the base module, 500 MB per feature module, 1.5 GB per individual asset pack, and 4 GB combined for modules plus install-time asset packs. Asset packs delivered fast-follow/on-demand have a separate larger cumulative allowance, but those delivery modes require a post-install transfer and do not satisfy the requirement that all AI models are ready at first launch offline. Therefore use install-time asset packs for the complete Play model inventory, and split the model inventory across packs under the individual pack limit. Verify actual compressed sizes with bundletool and Play Console; do not assume the approximate 2.28 GB raw model inventory will compress materially because model weights are already compressed/quantized.

Play install-time asset packs are downloaded by Play during installation/update. This is not a runtime cloud dependency, but it is an initial network transfer. Google Play's documented install-time asset packs are immediately available at app launch. Keep a complete offline sideload route for users who cannot use Play's transfer.

Official references:
- https://support.google.com/googleplay/android-developer/answer/9859372
- https://developer.android.com/guide/playcore/asset-delivery
- https://developer.android.com/guide/app-bundle/

## Model inventory and activation

The seven newly selected models are required distribution candidates:
- EfficientDet-Lite0 INT8
- Pose Landmarker Lite
- Silero VAD
- YAMNet
- SigLIP2 W8A16 (both image and text encoders, tokenizer/config and required metadata)
- Whisper multilingual Tiny (matching encoder, decoder and tokenizer; language/task tokens are read from the pinned tokenizer JSON)
- Granite 3.3 2B Instruct Q4_K_M (GGUF, tokenizer and exact Granite chat template/config)

Also preserve and include existing model inventory assets that have a cleared license and a tested runtime integration, including applicable Whisper tiny multilingual, SAM 2.1 Hiera Tiny, MediaPipe Selfie Segmenter, Udnie, Real-ESRGAN x4plus, RIFE 4.9, DeepFilterNet, Kokoro/Piper voices, and other existing production models. Do not duplicate mutually exclusive variants or obsolete assets merely to inflate the package; maintain all required supported model variants in the manifest and explain device/capability selection.

Granite TTM-R2 is a separate resource/time-series forecaster, not Granite 3.3 2B Instruct. Keep their runtime identities and capability roles separate.

Every model must have:
- exact immutable upstream revision and artifact URL/provenance;
- exact byte length and SHA-256 for every payload;
- model-weight, tokenizer, vocabulary, voice and metadata licenses as separate applicable records;
- preserved copyright, attribution and NOTICE texts;
- runtime engine/version, tensor contract, preprocessing and postprocessing contract;
- ABI/device/delegate compatibility and peak-memory budget;
- feature capability gate and model-specific acceptance tests.

A model is not production-ready because its file exists or its checksum matches. Do not mark it enabled until licensing, runtime contract, physical-device performance and failure-recovery gates pass.

## Runtime efficiency: include all, load only what is needed

All approved weights are distributed, but never load all model weights into RAM simultaneously. Use:
- lazy model/session initialization on feature demand;
- one central model registry with per-model state and capability declarations;
- a memory-aware scheduler with bounded concurrency and deterministic unload/release;
- shared FFmpeg-decoded frame/audio buffers where safe, avoiding repeated decode;
- model-specific input scaling, quantization/delegate selection and bounded inference queues;
- cancellation, low-memory fallback and graceful capability degradation;
- a small resident Granite context and bounded context/output; specialist vision/audio models are loaded only for their task and released after use.

FFmpeg remains the media decode/filter/encode/mux backend. It is not a model runtime. MOLI C++20 remains the editing execution authority. Granite plans structured edits; MOLI validates and executes allowlisted commands. No LLM-generated arbitrary shell/FFmpeg command execution.

## Secure local offline pack contract

Each complete model pack contains:
- versioned `manifest.json` with schema, pack version, app version compatibility, all model IDs, immutable revisions, exact paths, byte lengths, SHA-256, runtime format, tensor contract IDs and license IDs;
- all required model payloads and sidecar files;
- exact model license texts, source notices and attributions;
- top-level checksum manifest.

The local installer must:
- accept only a user-selected local `content://` document via Android Storage Access Framework;
- reject path traversal, absolute paths, symlinks, duplicate entries, unexpected files, oversized entries, decompression bombs, unsupported schemas and incompatible app versions;
- stage in app-private storage, enforce declared and hard byte limits, verify all hashes and sizes, validate runtime contracts, then atomically activate;
- preserve the previous working pack until the replacement is fully verified; recover from interrupted installs and support rollback;
- expose installed/missing/corrupt/incompatible/license-blocked/runtime-unavailable state per model;
- never fetch missing files from the internet and never activate a model whose license or runtime gate is unresolved.

## Alpha audit snapshot (code inspected at Alpha commit 90ced0a371ef6540775141397cc7e3c6ed75ea38)

- `BundledModelAssets.kt` extracts a fixed allowlist of Whisper tiny multilingual encoder/decoder/tokenizer, Silero VAD, YAMNet, EfficientDet-Lite0, Pose Landmarker Lite, Selfie Segmenter, SAM 2.1, Kokoro and Piper assets into app-private storage. Granite TTM-R2 remains a separate owner-import path. This is partial bundling, not a complete model-pack installer.
- `ModelDownloadManager.kt` contains an HTTPS download implementation and connectivity checks. This may remain only as an explicitly optional online convenience; it must not be called by offline provisioning or core offline features.
- `app/build.gradle.kts` has a generated bundled-assets copy task and includes its output directory in Android assets. Actual task execution, inputs, and release artifact inclusion must be verified in CI.
- At audit time, `docs/models.md` contradicted the Gradle packaging and `BundledModelAssets` implementation. A subsequent documentation commit reconciled its stated delivery policy; Gradle/runtime behavior still requires implementation and testing.
- The seven newly selected models were not found as integrated runtime assets/registrations in the inspected code search. Treat them as candidates, not integrated features.
- Granite TTM-R2 is not Granite 3.3 2B Instruct.
- Android ONNX Runtime was 1.28.0 at audit. The selected Qualcomm SigLIP2 export's documented runtime requirement must be reconciled and device-tested before enabling it. Do not globally upgrade ORT without regression tests for existing engines.
- A model source repository license is not sufficient evidence for redistribution of the exact weight artifact, tokenizer, vocabulary, voice, calibration files or metadata.

## Model-specific integration gates

| Model | Intended role | Runtime acceptance | Distribution acceptance |
|---|---|---|---|
| EfficientDet-Lite0 INT8 | Object detection | TFLite/MediaPipe adapter, resize/normalization, labels, output parity, ABI/device tests | Exact artifact, license and notices pinned |
| Pose Landmarker Lite | Pose/landmark detection | MediaPipe Tasks Vision task contract, delegate compatibility, landmark mapping and device tests | Exact task file, metadata, license and notices pinned |
| Silero VAD | Voice activity detection | ONNX sample rate, tensor names/shapes, chunk state, timestamps and cancellation | Exact ONNX, license and notices pinned |
| YAMNet | Audio-event classification | TFLite waveform/sample-rate contract, class map, windowing and event thresholds | Model and class-map license/notices pinned |
| SigLIP2 W8A16 | Image/text embedding | Both encoders, tokenizer/config, Qualcomm ONNX ops, ORT/QNN provider/version, image preprocessing and chipset acceptance | All encoder/tokenizer/config artifacts and licenses pinned |
| Whisper multilingual Tiny | Multilingual ASR | Matching pinned encoder/decoder/tokenizer, language/task prompts and timestamp alignment | The build fetches and verifies the tokenizer sidecar; never mix English-only decoder/tokenizer assets with multilingual weights |
| Granite 3.3 2B Instruct Q4_K_M | AI Director reasoning | llama.cpp Android JNI, Granite chat template, bounded context/output, structured tool validation, cancellation, memory/latency and physical-device tests | GGUF revision, tokenizer/chat template, model card and Apache-2.0 notices pinned |

## Existing licensing blockers

The current model documentation flags MODNet and LaMa for unresolved redistribution/commercial review. Keep these disabled from the public model pack until cleared in writing. Re-check all existing model weights and voice artifacts; do not infer their terms from the runtime library license. Any research-only or non-commercial model (including previously considered Demucs assets) is excluded from public redistribution unless the rights holder grants the necessary rights. XTTS is not in the installed inventory and must not be represented as included.

## Required implementation sequence

1. Inventory every model payload currently present in Alpha and every newly selected local payload. Record file size, SHA-256, immutable source revision, exact license, runtime and device target. Missing files are a hard pack-build failure.
2. Reconcile the Gradle model asset copy task, `BundledModelAssets`, registry, docs and capability gates. No duplicate model copies and no stale legacy downloads.
3. Add a deterministic offline pack builder that reads local files only and fails on missing files, missing hashes, missing license approvals or incompatible runtime metadata.
4. Add hardened SAF local installer, transactional activation, integrity validation, rollback and model readiness UI/state.
5. Integrate each selected model with its correct runtime and tensor contract. Do not claim integration before tests pass.
6. Add Google Play install-time asset pack modules, split to meet current Play limits, with all legally cleared model payloads available at first launch. Verify generated per-device delivery sizes with bundletool and Play Console.
7. Produce a complete offline sideload bundle containing the signed APK set and every model pack. Verify install from local storage/USB with no network.
8. Add airplane-mode instrumentation for cold start, model readiness, import, analysis, inference, editing, preview, project save/reopen, render and export.
9. Benchmark on representative supported physical devices: startup, peak RAM, model load latency, inference latency, thermal behavior, storage footprint and low-memory recovery.
10. Record build artifacts, sizes, hashes, ABI coverage, signing identity, model inventory and CI evidence. Do not cancel existing CI runs.

## Release acceptance checklist

- [ ] All legally cleared selected and existing models are present in Play install-time assets and the complete sideload bundle.
- [ ] All models have verified exact licenses/notices, immutable revisions, hashes, sizes and tensor contracts.
- [ ] Offline pack installation/import works locally without network.
- [ ] Missing, partial, malicious, corrupt, incompatible and license-blocked packs fail closed.
- [ ] Interrupted replacement preserves the previous working pack.
- [ ] No core editing path calls HTTP or waits for Firebase, billing, update or telemetry services.
- [ ] Airplane-mode end-to-end tests pass on supported physical devices.
- [ ] All models are lazily loaded and memory-scheduled; no requirement to hold every model in RAM.
- [ ] Play AAB and each install-time asset pack meet current Play limits; full sideload package installs correctly.
- [ ] CI proves deterministic packaging and excludes undeclared/unlicensed payloads.

## Completion status

The audit and delivery decision are documented, but the offline pack builder/installer, complete model integration, Play asset-pack wiring, licensing closure, physical-device performance tests and airplane-mode acceptance are **not yet completed**. Binary weights must be available locally in the approved build environment before the complete pack can be built and verified. Do not describe Director X as fully offline-ready until all release acceptance checks pass.
