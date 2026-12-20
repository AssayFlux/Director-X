# Director-X Beta — Native C++ Engine Plan

## Branch isolation policy

- This branch is an independent experimental line for the native C++ media engine.
- It must remain unrelated to `Alpha`: create it as an orphan/root-history branch with no shared ancestor.
- Do not open pull requests from Beta to Alpha or from Alpha to Beta.
- Do not merge, rebase, cherry-pick, or synchronize either branch with the other.
- Do not change the repository default branch or release branch as part of this work.
- Future movement of code between these lines requires a separate, explicit architectural decision and a deliberate transfer strategy.

## Scope of this phase

Build the Director-X C++ media-processing engine and integrate FFmpeg shared libraries for Android. Existing AI/ML components remain untouched. Python/CPython-based AI integration is deferred to a later decision.

### In scope

- C++ engine architecture, ownership and lifecycle.
- Android NDK and CMake build system.
- JNI boundary between the Android application and native engine.
- FFmpeg shared-library packaging and direct libav* integration.
- Media probing, demuxing, decoding, filtering, encoding and muxing.
- Audio processing, resampling and mixing.
- Timeline execution and render-graph foundation.
- Progress reporting, cancellation, errors and resource cleanup.
- Android Storage Access Framework integration, including safe access to `content://` URIs.
- ABI, packaging, licensing, symbol and 16 KB page-size validation.
- Native unit, integration and device-level regression tests.

### Out of scope for this phase

- Reworking, removing or migrating existing AI/ML functionality.
- CPython embedding or Python-based AI integration.
- New AI features or model runtimes.
- Unrelated UI redesign, product features or backend changes.
- Deleting the existing Kotlin processing implementation before native parity is demonstrated.

## Implementation phases

### Phase 0 — Baseline and compatibility inventory

- Inventory every existing media-processing entry point, caller, data model and test.
- Record current FFmpegKit commands, options, codecs, filters and supported formats.
- Identify Media3/MediaCodec responsibilities that should remain Android-platform integrations or be deliberately replaced.
- Establish golden media fixtures and expected output metadata/quality.
- Document current project formats and compatibility requirements.

**Exit criteria:** a complete Kotlin-to-native migration matrix and reproducible baseline tests.

### Phase 1 — Native build foundation

- Add a dedicated CMake-based native engine module.
- Pin the NDK, CMake, compiler flags and native dependency revisions.
- Define ABI targets aligned with the app's actual supported ABI policy.
- Establish reproducible native builds and package layout under Android's JNI library directories.
- Verify shared-library dependency closure, exported symbols and runtime loading.

**Exit criteria:** a minimal native library builds and loads on every supported ABI.

### Phase 2 — FFmpeg native distribution

- Inspect the pinned FFmpegKitNext AAR and its embedded shared libraries, headers, symbols and build configuration.
- Decide whether its libraries can be safely reused for direct C/C++ linking; otherwise build a dedicated FFmpeg shared-library package from pinned sources.
- Integrate the required libraries: libavformat, libavcodec, libavfilter, libavutil, libswscale and libswresample, subject to enabled features.
- Preserve source provenance, checksums, notices, corresponding source and license obligations.
- Validate ABI compatibility, Android API compatibility, relocations, transitive dependencies and 16 KB page alignment.

**Exit criteria:** the native engine links against the intended FFmpeg libraries and passes a device-side version/configuration probe on every supported ABI.

### Phase 3 — JNI and engine contracts

- Define a small, versioned JNI API; do not expose FFmpeg structs directly to Kotlin.
- Add native engine/session handles with deterministic ownership and destruction.
- Define structured errors, progress events, cancellation and thread-safety rules.
- Bridge Android file descriptors/SAF access safely; do not assume every selected media item has a filesystem path.
- Add lifecycle and stress tests for repeated creation, cancellation and cleanup.

**Exit criteria:** Kotlin can create, query, run, cancel and destroy native engine sessions without leaks or crashes.

### Phase 4 — Core media pipeline

Implement and test in this order:

1. Media probing and stream metadata.
2. Demuxing and packet handling.
3. Audio/video decoding.
4. Video filtering, scaling, pixel-format conversion and frame timing.
5. Audio filtering, resampling and mixing.
6. Encoding and muxing.
7. Progress, cancellation and robust error recovery.

**Exit criteria:** end-to-end native transcode and audio/video processing work on representative files and devices.

### Phase 5 — Timeline and render graph

- Port timeline scheduling and clip timing into C++.
- Implement track ordering, trim ranges, gaps, frame-rate/time-base handling and synchronization.
- Add a render graph for transforms, effects, transitions, overlays and compositing.
- Implement smart-render/pass-through decisions only where stream compatibility is proven.
- Keep rendering deterministic and testable independently of the UI.

**Exit criteria:** native engine can render representative multi-track projects with expected timing and output.

### Phase 6 — Incremental application migration

- Replace Kotlin FFmpeg command execution operation by operation with native engine calls.
- Keep Kotlin as the Android UI/platform integration layer.
- Preserve the old implementation as a temporary fallback during parity testing.
- Migrate callers only after equivalent tests pass.
- Do not change project file formats or user data compatibility without explicit approval.

**Exit criteria:** selected media-processing flows use the native engine with regression parity and no silent fallback.

### Phase 7 — Release and distribution readiness

- Build and test all supported ABIs.
- Validate APK and AAB native packaging and split behavior.
- Check 16 KB memory-page compatibility and native dependency loading.
- Verify crash symbols, reproducible build provenance and third-party notices.
- Complete licensing and codec/patent review for the exact enabled FFmpeg configuration.
- Run device acceptance tests for import, preview, edit, save, export, cancellation and recovery.

**Exit criteria:** documented native-engine acceptance evidence for a distributable build.

## Engineering rules

- Do not use FFmpegKit command execution as the final C++ engine architecture; call libav* APIs directly where appropriate.
- Avoid copying large media buffers across JNI. Prefer native-owned buffers and opaque handles.
- Use explicit time bases and rational timestamps; avoid floating-point time as the source of truth.
- Make cancellation, error propagation and resource cleanup first-class.
- Never silently claim hardware acceleration; detect and report the selected backend.
- Preserve existing project compatibility and user data.
- Do not add CPython or AI migration work to this phase without a separate decision.

## Decision gates

No phase is considered complete solely because it compiles. Each phase requires documented tests and evidence. Any change to scope, ABI support, FFmpeg licensing profile, project format or branch-isolation policy requires an explicit decision before implementation.
