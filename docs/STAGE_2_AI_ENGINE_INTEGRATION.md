# Stage 2 — AI engine integration and acceptance

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Working branch:** `stage-2/ai-engine-integration`  
**Base:** `Alpha`  
**Status:** IN PROGRESS — model downloads and inference/editor source paths have been added for Real-ESRGAN, RIFE v4.9, Udnie Fast NST, and SAM 2.1 image-mode point segmentation. End-to-end build/device acceptance is still pending.  
**Scope:** RVM AI Green Screen, Real-ESRGAN video upscaling, RIFE v4.9 frame interpolation, Fast Neural Style Transfer (Udnie), and SAM 2.1 tap-to-segment.

This document is an engineering gate record. A class, UI tile, model download, or successful Kotlin compile is not evidence that an AI feature is integrated. A feature may be changed to `available` only after its exact model artifact, license, inference contract, editor integration, and acceptance evidence are recorded.

## Repository and architecture constraints

- This work belongs only to `AssayFlux/Director-X` (hyphenated repository). The separate `AssayFlux/DirectorX` Kotlin/C++/Rust rewrite is out of scope.
- Reuse the existing ONNX Runtime 1.28.0 and `ModelDownloadManager` for ONNX-compatible engines; do not add a second inference runtime without a measured and documented reason.
- All active model downloads must use HTTPS, bounded transfer sizes, exact SHA-256 verification, temporary files, atomic promotion, cancellation cleanup, and offline/metered-network handling.
- No unpinned model may be downloaded or loaded. No engine may report ready based only on file existence or file length.
- Keep inference off the main thread. Bound memory, serialize access to stateful native sessions, propagate coroutine cancellation, and release tensors/sessions/native resources deterministically.
- Preview and export must use the same model and transform semantics. Lower-resolution preview is permitted, but it must be explicit and must not silently change the exported result's geometry or timing.
- AI output must preserve audio, timestamps, rotation, color metadata, aspect ratio, and source duration unless the user explicitly selects a documented change.
- Do not mark a capability as available until UI dispatch, project persistence/undo, preview, export, cancellation, failure recovery, and tests are all connected.

## Current source audit

| Engine | Existing source | Actual state on Alpha | Remaining acceptance gate |
|---|---|---|---|
| RVM AI Green Screen | `VideoMattingEngine.kt` | Still a stub; no model/inference/video path | GPL-3.0 source and separate weight-license review; recurrent-state implementation and end-to-end tests |
| Real-ESRGAN x4plus | `UpscaleEngine.kt` | Explicit model download with SHA-256; tiled frame inference; video frame extraction, orientation normalization, bounded image-sequence export, audio re-mux, editor clip replacement, progress and cancellation cleanup are wired | Validate exact graph on-device, export quality/metadata/audio, memory/thermal behavior, and editor round-trip on supported API/device targets |
| RIFE v4.9 | `FrameInterpolationEngine.kt` | Explicit model download with SHA-256; pair inference; intermediate-frame generation, bounded processing resolution, output-FPS conversion, orientation normalization, audio re-mux and editor clip replacement are wired | Validate graph/tensor parity, motion artifacts, source duration/audio sync, memory/thermal behavior and device export |
| Fast NST Udnie | `StyleTransferEngine.kt` | Explicit Udnie model download with SHA-256; ONNX image inference and video-frame stylization/audio re-mux are wired; other neural styles remain unavailable | Verify output against model reference images, resolve model-level SPDX/repository-license notices, and validate video quality/performance |
| SAM 2.1 Hiera Tiny | `TapToSegmentEngine.kt` | Explicit encoder+decoder downloads with SHA-256; positive point prompts; image-mode mask generation; largest-component contour conversion to editor FREEHAND mask; preview tap and editor mask integration | Validate ONNX output parity, tap coordinate mapping, mask contours, editor undo/save/render, and device memory/performance; model has no video-memory propagation |

The existing `AiToolRequirements` registry now exposes the four user-requested model downloads as `MODEL_DOWNLOAD_REQUIRED`, with exact model pins and mandatory checksums. The engines verify model checksums off the UI thread before their model states become READY. The capability registry and release claims must remain gated until the acceptance evidence above is complete. RVM remains unavailable.

## Implementation progress on the Stage 2 branch

- **Video upscaling:** optional Real-ESRGAN x4plus ONNX download, mandatory SHA-256 verification, overlapping 128px tiles with overlap cropping, bounded per-frame output allocation, video frame processing, audio re-mux, and editor clip replacement are implemented in source.
- **Frame interpolation:** optional RIFE v4.9 ONNX download, mandatory SHA-256 verification, RIFE pair inference, bounded-resolution frame generation, output frame-rate conversion, audio re-mux, and editor clip replacement are implemented in source.
- **Style transfer:** optional Udnie Fast NST ONNX download and inference are wired for images and video; model-free Pencil Sketch remains available. Other neural presets remain unavailable.
- **Tap-to-segment:** optional SAM 2.1 Hiera Tiny encoder/decoder downloads, point-prompt inference, mask upsampling, contour vectorization, preview tap mode, and editable FREEHAND mask insertion are wired. This export is image-mode only; it does not include SAM2 video propagation.
- **Model lifecycle:** the four model cards expose explicit download, progress, cancellation, retry, checksum verification, and removal. No large model is bundled in the APK or downloaded automatically.
- **Acceptance boundary:** these are source-level implementation claims, not build/device test results. End-to-end export, model graph parity, memory, thermal, cancellation/recovery, and API-level validation remain outstanding. Stage 2 remains IN PROGRESS.

## External artifact and license research update

Research performed against upstream model/repository pages (15 December 2026):

- **Real-ESRGAN:** a candidate FP32 ONNX export is available at immutable Hugging Face commit `238b42ef61dcf2cd2c8b3632208ae29b847f194d`. The hosting model card declares BSD-3-Clause and reports a rounded size of 67.1 MB. Its documented graph contract is input `input`, float32 NCHW RGB in 0..1, output `output`, float32 RGB at 4x. The model card's published SHA-256 values refer to source `.pth` weights, **not** this ONNX export; no verified ONNX SHA-256 is currently available. This candidate is not activated until the exact ONNX bytes are independently obtained, hashed, size-checked, and graph-validated.
- **AnimeGANv2:** the upstream repository's terms restrict use to non-commercial purposes unless separate written commercial authorization is obtained. Its source and pretrained weights must not be described as generally Apache/MIT-licensed or shipped in a commercial build without documented authorization.
- **Fast Neural Style Transfer:** the candidate implementation repository `yakhyo/fast-neural-style-transfer` declares MIT and includes ONNX weights, but individual weight files still need immutable source revisions, SHA-256/size verification, and provenance review before any style is registered as downloadable.
- **RIFE NCNN/Vulkan:** the `nihui/rife-ncnn-vulkan` implementation repository declares MIT. This does not by itself settle the separate RIFE model checkpoint terms or provide an Android NDK build. The upstream README lists v4.6 among model versions; native Android packaging and 16 KB ELF validation remain outstanding.
- **RVM:** the official repository identifies GPL-3.0. The source-code license does not establish the separate rights for the pretrained ONNX weights. Do not ship it until both the code-license compatibility and exact weight terms are approved.

These findings narrow candidate selection; they do not replace artifact verification, legal review, implementation, or acceptance testing.

## Per-engine completion requirements

### A. RVM AI Green Screen

1. Obtain an owner/legal decision for the GPL-3.0 upstream implementation and the exact selected weight artifact. The source-code license does not establish the weight license. Do not ship a GPL implementation or weight until compatibility with the root custom license, commercial distribution, and F-Droid posture is approved.
2. Pin a specific MobileNetV3 model artifact, exact source revision, input/output tensor names and shapes, recurrent-state tensor names/shapes, normalization, downsample behavior, and SHA-256.
3. Implement recurrent state initialization/reset on seek, discontinuity, resolution change, clip boundary, and failed inference. Never carry hidden state between unrelated clips or projects.
4. Implement alpha refinement/compositing with correct premultiplication and edge handling. Verify hair, motion blur, fine detail, transparent output, solid color, blur, and replacement-image modes.
5. Connect the same frame processor to preview and export; preserve frame order and reset state at deterministic boundaries.
6. Add model lifecycle, cancellation, corrupted-file, low-memory, thermal, and long-video tests. If licensing cannot be approved, retain MediaPipe Selfie Segmentation as the supported background-removal feature and keep RVM marked planned.

### B. Real-ESRGAN video upscaling

1. Candidate: FP32 `RealESRGAN_x4plus.onnx` from `thisismert/real-esrgan-onnx` at immutable commit `238b42ef61dcf2cd2c8b3632208ae29b847f194d`; no published ONNX SHA-256 (the model card's listed hashes refer to source `.pth` weights, not this ONNX export); upstream card declares BSD-3-Clause and documents the `input` float32 NCHW RGB 0..1 / `output` float32 RGB 4x contract. This is a candidate pin, not an activated model: independently download and calculate a new SHA-256 for the exact ONNX bytes, inspect graph metadata, verify conversion provenance and license notices, then record exact byte size before activation. Do not activate general-x4v3 until separately pinned.
2. Inspect ONNX graph metadata and validate tensor names, layout, channel order, normalization, output scale, dynamic/fixed dimensions, and opset using the exact artifact.
3. Implement checked dimension arithmetic and output-size limits before allocation. Tile with overlap and deterministic edge blending; avoid seams and prevent integer overflow/OOM on large sources.
4. Add a bounded session lifecycle and CPU execution path first. Do not claim GPU/NPU acceleration without provider probing and device-specific correctness tests.
5. Integrate video frame extraction and encoding while preserving timestamps, frame rate, rotation, audio, color metadata, and cancellation-safe output cleanup.
6. Verify identity/known-image goldens, tiled-vs-untiled parity, 2x/4x dimensions, odd frame sizes, alpha behavior, and representative device memory/thermal behavior.

### C. RIFE v4.9 frame interpolation

1. Pin the exact RIFE v4.6 model pair and its redistribution terms; record source revision, build recipe, byte sizes, and SHA-256.
2. Build the native bridge from reviewed source using the repository's pinned NDK/toolchain. Record compiler flags, source hashes, ABI coverage, and reproducible build evidence.
3. Verify every packaged `librife.so` ELF LOAD segment is 16 KB aligned and the exact APK/AAB packaging passes the repository alignment checks. Do not add a prebuilt binary without provenance.
4. Explicitly gate unsupported devices/ABIs and Vulkan capability. Provide a truthful unsupported-device state; do not silently duplicate frames while reporting that RIFE ran.
5. Implement deterministic 2x/4x/8x timestamp generation, scene-cut/discontinuity handling, state/resource cleanup, bounded tile/VRAM use, and cancellation.
6. Integrate audio time-stretch or pitch-preserving policy as an explicit user-visible choice. Preserve audio duration and sync; frame multiplication alone must not desynchronize the soundtrack.
7. Test known synthetic motion, scene cuts, repeated frames, variable frame rate, rotation, audio sync, low-memory failure, and device capability fallback.

### D. AnimeGANv2 and Fast NST style transfer

1. Treat every style as a separate artifact with its own exact URL/revision, SHA-256, size, model graph, input/output contract, license, and attribution. Do not assume all weights in a model family share a license.
2. Exclude any research-only/non-commercial style weights from commercial builds unless the owner obtains appropriate rights. Do not use Studio/artist names in marketing claims without a separate trademark/endorsement review.
3. Validate normalization, RGB/BGR order, tensor shape, output range, color conversion, fixed input size, and edge/tile blending against golden images.
4. Implement per-style download/delete/recovery, one bounded inference session, memory-aware image tiling, cancellation, and deterministic cleanup.
5. Connect style selection to the editor's effect model, undo/redo, preview, and export. Ensure frame-to-frame stability; test temporal flicker and color pumping on motion clips.
6. Keep the model-free Pencil Sketch path distinct from learned AI styles and do not describe it as an AnimeGAN/Fast NST model.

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
- [ ] Native engines pass 16 KB ELF and package alignment checks for every shipped ABI.
- [ ] Lint, JVM tests, instrumentation, static/security checks, and relevant performance/memory tests pass on the final candidate SHA.
- [ ] README, generated capability registry, AI requirement registry, model registry, notices, and user-facing availability all agree.

## Changes made on the Stage 2 branch so far

- Corrected the RVM stub's inaccurate MIT statement: the model registry records GPL-3.0 for the upstream code, and weight licensing is a separate unresolved question.
- Corrected the Real-ESRGAN general-x4v3 variant metadata so its filename/size match the engine's declared target constants.
- Expanded `AiToolRequirementsTest` to assert that all four Stage 2 engines remain unavailable, non-downloadable, and checksum-blocked until verified integration exists.
- No model bytes, native libraries, or feature-availability claims have been added. This is intentional: the repository does not yet contain sufficient pinned artifacts or legal/runtime evidence to activate these engines safely.

## Completion decision

Stage 2 remains **in progress**. Do not change the public capability registry from `planned` to `available` until the per-engine and shared acceptance gates above have passed. In particular, RVM is blocked on owner/legal approval; RIFE is blocked on a provenance-backed native build; Real-ESRGAN and style transfer are blocked on exact model artifacts and validated inference contracts.
