> **Current status — 16 Dec 2026:** Live implementation and CI evidence are tracked in [Beta completion status](BETA_COMPLETION_STATUS_2026-12-16.md). This plan is being completed on `Beta`. MediaPipe + Kotlin + MODNet ONNX Runtime is the approved AI Green Screen architecture. C++/JNI and Rust/JNI are not requirements and must not be added unless later profiling demonstrates a specific bottleneck that cannot be solved in the existing stack. Source integration is not the same as device acceptance; see the model catalogue and current Beta CI before release decisions.

# Stage 2 — AI engine integration and acceptance

> **Historical baseline:** [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md) records an earlier repository snapshot. The notes below distinguish implemented source from verified behavior; inspect the latest Beta commit and its own CI run before release decisions.


**Working branch:** `Beta`  
**Base:** `Alpha` (Beta-only changes; do not merge until acceptance is complete)  
**Status:** IN PROGRESS — MediaPipe standard segmentation and MODNet HD ONNX matting are integrated at source level. Remaining work is Kotlin mask refinement/controls, preview/export correctness, licensing evidence, and automated plus physical-device acceptance.  
**Scope:** MODNet HD portrait matting, Real-ESRGAN video upscaling, RIFE v4.9 frame interpolation, Fast Neural Style Transfer (Udnie), and SAM 2.1 tap-to-segment.

This document is an engineering gate record. A class, UI tile, model download, or successful Kotlin compile is not evidence of end-to-end correctness. In the public capability registry, `available` plus `model_gated` means the source/runtime path is wired and an optional model download is registered; it does not mean device acceptance or release approval. Stage 2 remains in progress until the exact model graph, license, inference contract, editor integration, and device acceptance evidence are recorded.

## Repository and architecture constraints

- This work belongs only to `AssayFlux/Director-X` (hyphenated repository).
- Reuse the existing ONNX Runtime 1.28.0 and `ModelDownloadManager` for ONNX-compatible engines; do not add a second inference runtime without a measured and documented reason.
- All active model downloads must use HTTPS, bounded transfer sizes, exact SHA-256 verification, temporary files, atomic promotion, cancellation cleanup, and offline/metered-network handling.
- No unpinned model may be downloaded or loaded. No engine may report ready based only on file existence or file length.
- Keep inference off the main thread. Bound memory, serialize access to stateful native sessions, propagate coroutine cancellation, and release tensors/sessions/native resources deterministically.
- Preview and export must use the same model and transform semantics. Lower-resolution preview is permitted, but it must be explicit and must not silently change the exported result's geometry or timing.
- AI output must preserve audio, timestamps, rotation, color metadata, aspect ratio, and source duration unless the user explicitly selects a documented change.
- Do not mark a capability as available until UI dispatch, project persistence/undo, preview, export, cancellation, failure recovery, and tests are all connected.

## Current source audit

| Engine | Existing source | Actual state on Beta | Remaining acceptance gate |
|---|---|---|---|
| MODNet AI Background | `VideoMattingEngine.kt` + Media3 `SegmentationGlEffect` | Pinned quantized ONNX download, checksum verification, Kotlin ONNX inference, Pro effect dispatch and Media3 preview/export integration are wired | Complete Kotlin mask refinement and feather/shrink controls; verify model output contract, temporal stability, audio/timing preservation, entitlement and device acceptance |
| Real-ESRGAN x4plus | `UpscaleEngine.kt` | Explicit model download with SHA-256; tiled frame inference; video frame extraction, orientation normalization, bounded image-sequence export, source-audio AAC encoding, editor clip replacement, progress and cancellation cleanup are wired | Validate exact graph on-device, export quality/metadata/audio, memory/thermal behavior, and editor round-trip on supported API/device targets |
| RIFE v4.9 | `FrameInterpolationEngine.kt` | Explicit model download with SHA-256; pair inference; intermediate-frame generation, bounded processing resolution, output-FPS conversion, orientation normalization, audio-aware AAC export and editor clip replacement are wired | Validate graph/tensor parity, motion artifacts, source duration/audio sync, memory/thermal behavior and device export |
| Fast NST Udnie | `StyleTransferEngine.kt` | Explicit Udnie model download with SHA-256; ONNX image inference and video-frame stylization/audio-aware AAC export is wired; other neural styles remain unavailable | Verify output against model reference images, resolve model-level SPDX/repository-license notices, and validate video quality/performance |
| SAM 2.1 Hiera Tiny | `TapToSegmentEngine.kt` | Explicit encoder+decoder downloads with SHA-256; positive point prompts; image-mode mask generation; largest-component contour conversion to editor FREEHAND mask; preview tap and editor mask integration | Validate ONNX output parity, tap coordinate mapping, mask contours, editor undo/save/render, and device memory/performance; model has no video-memory propagation |

The existing `AiToolRequirements` registry exposes model downloads as `MODEL_DOWNLOAD_REQUIRED`, with exact model pins and mandatory checksums. Model checksums are verified off the UI thread before model states become READY. The capability registry and release claims must remain gated until acceptance evidence is complete. MODNet ONNX inference and Pro-gated Media3 effect dispatch are integrated. Kotlin is the implementation and reference path; C++/JNI and Rust/JNI are explicitly out of scope for this plan.

## Implementation progress on the Stage 2 branch

- **Video upscaling:** optional Real-ESRGAN x4plus ONNX download, mandatory SHA-256 verification, overlapping 128px tiles with overlap cropping, bounded per-frame output allocation, video frame processing, audio re-mux, and editor clip replacement are implemented in source.
- **Frame interpolation:** optional RIFE v4.9 ONNX download, mandatory SHA-256 verification, RIFE pair inference, bounded-resolution frame generation, output frame-rate conversion, audio re-mux, and editor clip replacement are implemented in source.
- **Style transfer:** optional Udnie Fast NST ONNX download and inference are wired for images and video; model-free Pencil Sketch remains available. Other neural presets remain unavailable.
- **Tap-to-segment:** optional SAM 2.1 Hiera Tiny encoder/decoder downloads, point-prompt inference, mask upsampling, contour vectorization, preview tap mode, and editable FREEHAND mask insertion are wired. This export is image-mode only; it does not include SAM2 video propagation.
- **Model lifecycle:** the four model cards expose explicit download, progress, cancellation, retry, checksum verification, and removal. No large model is bundled in the APK or downloaded automatically.
- **Acceptance boundary:** these are source-level implementation claims, not build/device test results. End-to-end export, model graph parity, memory, thermal, cancellation/recovery, and API-level validation remain outstanding. Stage 2 remains IN PROGRESS.

## External artifact and license research update

Artifact pins and license notes (16 December 2026):

- **Real-ESRGAN x4plus:** `bukuroo/RealESRGAN-ONNX`, immutable revision `a1f365e2ef85ca5d4c66325e76bc7e26374c9642`, file `real-esrgan-x4plus-128.onnx`, 67,160,311 bytes, SHA-256 `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d`, BSD-3-Clause. The re-host's model card identifies it as byte-identical to the pinned upstream artifact.
- **RIFE v4.9:** `edgetools/rife`, immutable revision `18dcfbe2c349d5922e353708153581d2039c576c`, `rife49.onnx`, 21,458,882 bytes, SHA-256 `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f`, MIT. This is an ONNX Runtime CPU path, not the previously considered NCNN/Vulkan native build.
- **Fast NST Udnie:** `onnxmodelzoo/udnie-9`, immutable revision `ab74109f694dc8117f5e39a8571ac53bf83618f6`, `udnie-9.onnx`, 6,728,029 bytes, SHA-256 `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d`. The model README carries an SPDX BSD-3-Clause notice while Hugging Face repository metadata says Apache-2.0; preserve both notices and obtain owner/legal confirmation before commercial redistribution. Only Udnie is registered; other neural styles are not downloadable.
- **SAM 2.1 Hiera Tiny:** `cstr/sam2.1-hiera-tiny-ONNX`, immutable revision `faf41b83f58802f81d241f941bc71490799871bc`, encoder 109,473,919 bytes and decoder 20,655,795 bytes, both SHA-256-pinned, Apache-2.0. The ONNX export is image-mode only; the app builds sampled mask keyframes by rerunning the image model at block-matched points. It does not include SAM2 video-memory propagation.
- **AnimeGANv2 / MODNet:** AnimeGANv2's upstream terms restrict use to non-commercial purposes unless separate written authorization is obtained. MODNet's current repository LICENSE and README are Apache-2.0; the maintainer confirmed the licence change in issue #53 after the paper was accepted. The earlier 2020 non-commercial statement predates that change. Director X pins the Xenova quantized ONNX export and preserves notices.

The pins and license metadata are recorded in [models.md](models.md). A verified checksum proves byte identity, not runtime correctness or legal clearance.

## Per-engine completion requirements

### A. MODNet HD portrait matting

1. **Architecture:** MediaPipe + Kotlin is the standard/free path; MODNet ONNX Runtime + Kotlin is the HD path. Custom C++/JNI and Rust/JNI are out of scope unless profiling demonstrates a specific need.
2. **RVM is explicitly excluded**; do not add its code, models, weights, or dependencies.
2. Use the current Apache-2.0 license for MODNet code and pretrained model; retain the license and attribution notices. The historical 2020 non-commercial statement predates the maintainer's 2022 confirmation that the license was changed after paper acceptance.
3. Use the pinned Xenova/modnet quantized ONNX export recorded in docs/models.md; verify its downloaded SHA-256, size bounds, and provenance before session creation.
4. Keep any reference/export tooling outside the Android app. Compare the exact pinned ONNX outputs against a trusted MODNet reference before accepting the graph.
5. Keep inference in Kotlin using the existing ONNX Runtime Android dependency and the current bounded preprocessing/inference path. Validate tensor names/shapes, normalization, output range, dimensions, memory bounds, CPU/XNNPACK provider behavior, and ONNX-vs-reference output parity for the exact pinned artifact. Preserve source aspect ratio through preprocessing and mask reconstruction; do not stretch portrait or landscape frames to a square. If the pinned graph requires fixed square input, use a validated pad/crop transform and test its inverse mapping.
6. Complete Kotlin mask refinement: temporal smoothing with seek/dimension/gap resets, edge-aware refinement where it measurably improves hair/fine edges, and user-facing feather/shrink controls wired into saved effect parameters. Keep processing deterministic, cancellation-safe, allocation-bounded, and off the main thread. Add focused tests for edge preservation, flicker, seek resets, portrait/landscape geometry, aspect-ratio round trips, and 4K limits.
7. Verify preview/export parity using the selected MODNet model in both paths and integrate HD export through the existing Media3 path while preserving audio, FPS, rotation, timestamps, progress, cancellation, and cleanup. Keep premium export disabled until subscription verification and all device acceptance tests pass.

If commercial rights cannot be cleared, retain MediaPipe Selfie Segmentation as the supported free preview/export engine and leave premium HD matting unavailable.

### B. Real-ESRGAN video upscaling

1. Active optional artifact: `bukuroo/RealESRGAN-ONNX` revision `a1f365e2ef85ca5d4c66325e76bc7e26374c9642`, `real-esrgan-x4plus-128.onnx`, 67,160,311 bytes, SHA-256 `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d`, BSD-3-Clause. The selected export is 128px-tile x4plus. Its exact Android graph contract must still be validated against the file on-device; no GPU/NPU provider is claimed.
2. Inspect ONNX graph metadata and validate tensor names, layout, channel order, normalization, output scale, dynamic/fixed dimensions, and opset using the exact artifact.
3. Implement checked dimension arithmetic and output-size limits before allocation. Tile with overlap and deterministic edge blending; avoid seams and prevent integer overflow/OOM on large sources.
4. Add a bounded session lifecycle and CPU execution path first. Do not claim GPU/NPU acceleration without provider probing and device-specific correctness tests.
5. Integrate video frame extraction and encoding while preserving timestamps, frame rate, rotation, audio, color metadata, and cancellation-safe output cleanup.
6. Verify identity/known-image goldens, tiled-vs-untiled parity, 2x/4x dimensions, odd frame sizes, alpha behavior, and representative device memory/thermal behavior.

### C. RIFE v4.9 frame interpolation

1. The selected artifact is `edgetools/rife/rife49.onnx`, revision `18dcfbe2c349d5922e353708153581d2039c576c`, 21,458,882 bytes, SHA-256 `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f`, MIT. This implementation uses ONNX Runtime CPU; no NCNN/Vulkan library is shipped.
2. Validate the exact ONNX graph names, tensor layout, normalization, padding, output range, and numeric parity against reference frames.
3. Validate 2x/4x/8x output frame rates, source-duration/audio synchronization, rotation normalization, memory limits, cancellation, and recovery on representative devices.
4. Test scene cuts, repeated frames, variable-frame-rate sources, odd dimensions, and unsupported output frame rates. The current export rejects unsupported frame-rate combinations rather than silently changing timing.

### D. AnimeGANv2 and Fast NST style transfer

1. The only active neural style is Udnie: `onnxmodelzoo/udnie-9` revision `ab74109f694dc8117f5e39a8571ac53bf83618f6`, 6,728,029 bytes, SHA-256 `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d`. Preserve the README's BSD-3-Clause model-level notice and the repository's Apache-2.0 metadata; resolve the license interpretation before commercial redistribution.
2. Image and video inference are wired with RGB NCHW 0..255 input and clipped RGB output 0..255. Validate these contracts against the exact model graph and reference images.
3. Validate image/video output quality, memory bounds, temporal flicker, cancellation, audio sync, rotation, and export cleanup on representative devices.
4. Other neural style presets and AnimeGANv2 remain unavailable. Keep the model-free Pencil Sketch path distinct from learned AI styles.

### E. SAM 2.1 tap-to-segment

1. The selected image-mode export is `cstr/sam2.1-hiera-tiny-ONNX` revision `faf41b83f58802f81d241f941bc71490799871bc`, Apache-2.0. Download the encoder (109,473,919 bytes) and decoder (20,655,795 bytes) only after explicit user action; verify both SHA-256 values before session creation.
2. Validate encoder preprocessing (RGB, 1024×1024, mean/std), decoder tensor names/shapes, point coordinate scaling, positive/negative labels, multimask selection, bilinear mask upsampling, and thresholding against the model's CPU reference.
3. Validate preview coordinate mapping through clip transforms, source-time mapping for trimmed/speed-adjusted clips, rotation, flips, and mask persistence/undo.
4. The current export is image-mode only. It does not include SAM2 video memory or mask propagation; do not imply that a still-frame selection tracks a moving object.
5. Validate contour vectorization and editor FREEHAND mask rendering for thin, disconnected, concave, and small objects; fail safely if no usable contour is produced.

## Shared acceptance matrix

A target engine is not complete until all applicable checks pass on the same commit:

- [ ] Exact model/native artifact pinned with source revision, license, size, SHA-256, and notices.
- [ ] Mandatory checksum and maximum-byte enforcement tested, including mismatch, truncation, cancellation, offline, metered network, and insufficient storage.
- [ ] Model/session lifecycle tested across repeated open/close, process recreation, deletion, and corrupted cache.
- [ ] Inference golden tests validate tensor preprocessing, output dimensions, numeric tolerances, and deterministic behavior.
- [ ] Cancellation leaves no partial output and releases decoder, encoder, tensor, session, and native resources.
- [ ] Low-memory and unsupported-device paths fail safely without crashing or claiming success.
- [ ] Editor UI dispatch, entitlement checks, undo/redo, project save/reopen, preview, and export are integrated.
- [ ] Video round-trip tests preserve duration, timestamps/frame rate, audio sync, rotation, color metadata, and source media.
- [ ] API 26 minimum-supported path and representative current API/device/ABI matrix pass.
- [ ] Every third-party native AAR shipped in the app passes 16 KB ELF and package alignment checks for every shipped ABI. This does not imply a custom C++/JNI or Rust/JNI implementation is required.
- [ ] Lint, JVM tests, instrumentation, static/security checks, and relevant performance/memory tests pass on the final candidate SHA.
- [ ] README, generated capability registry, AI requirement registry, model registry, notices, and user-facing availability all agree.

## Beta implementation update

- Added optional, checksum-pinned downloads and model status/progress/retry/remove controls for Real-ESRGAN, RIFE 4.9, Udnie Fast NST, and SAM 2.1. Downloads are user-initiated; no large AI weights are bundled or fetched automatically.
- Added background checksum verification before model states become READY, plus cancellable download jobs and cleanup.
- Connected Real-ESRGAN and RIFE video frame processing/export into the existing editor delegate and FFmpeg sequence/audio path.
- Connected Udnie neural style inference for image and video clips.
- Connected SAM 2.1 point prompts to the preview surface and converts the selected frame's largest mask component to an editable FREEHAND mask.
- Added mask-vectorizer tests and updated model registry/requirement tests. These tests have not yet been run against the current Beta head.
- **Not accepted yet:** no claim of end-to-end correctness until current Beta builds, model graph parity, video export, cancellation/recovery, memory, and supported API/device checks pass. See [Beta completion status](BETA_COMPLETION_STATUS_2026-12-16.md) for the latest exact-SHA evidence.

## Completion decision

Stage 2 remains **in progress**. Keep model-gated reachability distinct from end-to-end acceptance. For AI Green Screen, MediaPipe remains the standard segmentation path and MODNet quantized ONNX via Kotlin/ONNX Runtime is the HD path. The required remaining work is Kotlin mask refinement and controls, preview/export parity, entitlement verification, model artifact/license evidence, and physical-device quality/performance acceptance. C++/JNI and Rust/JNI are not planned deliverables and must not block completion.


## Geometry corrections (2026-12-16)

- Real-ESRGAN tile stitching now removes half of the shared source overlap from each neighboring tile. The previous implementation removed the full overlap on both sides and could leave uncovered output strips. The transform is centralized in `AiInferenceGeometry` and covered by host JVM tests.
- SAM 2.1 preprocessing now preserves the source aspect ratio, resizes the longest side to 1024, pads the remaining right/bottom area with normalized zeros, and maps point prompts using the same resize scale. Decoder masks are cropped to the unpadded 256-space region before resampling to the editor mask aspect ratio. These transforms have host JVM regression coverage.
- These corrections address deterministic image geometry only; they do not substitute for model-output parity tests or on-device editor/export acceptance.
