# Director X — Beta completion and verification status

**Updated:** 16 December 2026, 12:40 UTC  
**Repository:** `AssayFlux/Director-X`  
**Working branch:** `Beta`  
**Source snapshot before this report:** `1ec27ab284569ebc9ac9afb903930e7db7478d0b`  
**Integration target:** `Alpha` — read-only during this task; no merge or PR created  
**Release decision:** **NO-GO / engineering acceptance still in progress**

This is the live status record for the current Beta work. It supersedes stale Alpha-head status banners in earlier engineering summaries, but does not rewrite historical audit evidence. The root README and `docs/README.md` link here.

## Architecture decision — AI Green Screen

The approved implementation stack is:

- **MediaPipe Selfie Segmentation + Kotlin** for the standard/free background-removal path.
- **MODNet quantized ONNX + ONNX Runtime Android + Kotlin** for the selected HD portrait-matting path.
- **Kotlin** owns preprocessing, aspect-ratio mapping, temporal smoothing, effect parameters, resource lifecycle and export integration.

C++/JNI and Rust/JNI are explicitly out of scope and are not completion requirements. They may be reconsidered only if reproducible profiling demonstrates a bottleneck that the existing stack cannot meet. Do not add empty native scaffolding.

## Changes implemented on Beta

- MODNet download is pinned to a repository revision and SHA-256; the model is user-downloaded and not bundled.
- ONNX session creation checks the declared input and output names. Inference is bounded to 4K UHD pixel count; larger/invalid frames fail closed.
- Preprocessing now uses centered aspect-preserving letterboxing into the fixed 512-square input and maps the output matte back through the same geometry. Portrait, landscape, square and extreme-ratio geometry has JVM tests.
- MODNet inference and MediaPipe standard segmentation remain in the existing Media3 effect pipeline.
- Temporal matte smoothing blends adjacent forward frames and resets on seeks, timestamp gaps and dimension changes.
- Background-removal effect defaults now expose **Feather** and **Shrink** controls. Feather controls the alpha transition; shrink uses a bounded neighborhood erosion in the GL mask shader. Both parameters are persisted with the effect and passed into preview/export shader creation.
- Selecting MODNet now uses the same model path in preview and export when the verified model is ready; export still fails explicitly if a selected MODNet model is unavailable rather than silently downgrading.
- Preview recovery retries the targeted transient Media3 decoder initialization/query/decode/resource-reclaimed failures once, preserves playhead and requested playback state, and only shows the hard error state after repeated failure.
- Android instrumentation fixtures were updated for the added `VideoMattingEngine` constructor dependency after CI identified six compile errors.

## CI evidence and current state

- Earlier Beta run [#1302](https://github.com/AssayFlux/Director-X/actions/runs/49797390823) built the QA APK successfully and passed Firebase backend checks. Its Android test compilation failed because six instrumentation fixtures omitted the new `videoMattingEngine` argument. Those six fixtures have since been updated.
- The same run's static checks identified missing Android 17 audio-hardening smoke-test wording in the README. That README section has since been added.
- Run [#1319](https://github.com/AssayFlux/Director-X/actions/runs/49798722813) targets source snapshot `1ec27ab284569ebc9ac9afb903930e7db7478d0b`; it was pending when this status was written. Do not treat it as a pass. Later commits require a new exact-SHA run.
- API 37 acceptance in run #1302 had zero observed tests because instrumentation compilation failed. The reported “regressions” were missing test results, not observed runtime test failures. Three explicitly `@RequiresDevice` cases remain excluded from managed emulators and require physical-device acceptance.

## Remaining work before the feature can be called complete

1. Verify the exact pinned MODNet ONNX graph against a trusted reference: tensor names, shapes, normalization, output range and numeric parity. Source metadata checks alone are not sufficient.
2. Verify feather/shrink behavior visually on hair, fine strands, fingers, motion blur and fast movement; tune defaults only from representative clips.
3. Verify preview/export model parity, alpha compositing, frame orientation, timestamps, audio, FPS, cancellation, cleanup and repeated session lifecycle.
4. Verify 1080p and 4K UHD exports on supported physical Android devices. Capture frame-time, peak memory, sustained thermal behavior and failure logs.
5. Verify Pro entitlement behavior for new, imported and restored projects at preview and export boundaries.
6. Reconfirm the exact ONNX artifact's provenance and commercial redistribution terms with owner/legal review. The upstream MODNet license history and the ONNX conversion artifact must both be considered; a checksum is not legal clearance.
7. Run exact-head JVM, static/supply-chain, QA APK, API 35, API 36 and API 37 workflows successfully. Complete the separate physical-device tests that managed emulators cannot perform.

## Other repository/release gates

The following are not claimed complete by this Beta feature work: Firebase production deployment, Play Console product configuration and real purchase lifecycle, signed production AAB and split verification, branch protection, FFmpeg upstream provenance/source-offer review, C2PA signing/verification, privacy/Data Safety owner approval, and root LICENSE legal placeholders.

## Branch and PR policy

All current changes are on `Beta`. Do not commit directly to `Alpha`, merge Beta into Alpha, or create a PR until the requested implementation and its exact-head verification are complete. Keep the release decision NO-GO while any required evidence is missing.
