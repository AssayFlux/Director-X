# Four Native FFmpeg Operations

Status: **C++ implementation, JNI declarations/exports, typed-engine dispatch, and
feature compatibility routing are present on Beta. End-to-end acceptance is still
pending CI and Android emulator/device execution.** FFmpeg remains pinned to 9.0.2.

This document tracks implementation evidence separately from validation. A source
implementation is not considered complete until the real FFmpeg 9.0.2 runtime,
instrumentation tests, output verification, cancellation and resource limits pass.

## Alpha behavior to preserve

| Operation | Required behavior |
|---|---|
| Reverse | Reverse video and audio when the selected range contains audio; preserve valid silent/video-only ranges; honor trim bounds and playback speed. |
| Image sequence | Encode the ordered frame sequence at the requested 1–120 fps, retain optional source audio, honor audio offset/duration and stop at the shorter stream. |
| Subtitle burn-in | Burn ASS/SSA subtitles into video with the FFmpeg subtitles/libass filter and Android font fallback; preserve audio. |
| Loudness normalization | Apply single-pass EBU R128 `loudnorm=I=<target>:TP=<truePeak>:LRA=11`; re-encode audio and stream-copy video/subtitle streams where supported. |

## Current Beta implementation map

| Layer | Current source |
|---|---|
| Typed operation IDs and options | `NativeMediaContracts.kt` |
| Image frame/audio descriptors and operation-specific requests | `NativeMediaOperationRequests.kt` |
| JNI declarations and parameter validation | `NativeMediaBridge.kt` |
| Kotlin staging, cancellation, atomic output and output probing | `NativeMediaOperations.kt` |
| Typed job dispatch | `NativeMediaEngineImpl.kt` |
| Feature-facing compatibility methods | `FFmpegEngine.kt` |
| C++ implementations | `native_media_bridge.cpp` |
| Build and FFmpeg C-library linkage | `app/src/main/cpp/CMakeLists.txt` |

C++ functions and JNI exports now exist for all four operations:

- `reverseClipNative` / `nativeReverseClip`
- `encodeImageSequenceNative` / `nativeEncodeImageSequence`
- `burnSubtitlesNative` / `nativeBurnSubtitles`
- `normalizeLoudnessNative` / `nativeNormalizeLoudness`

The typed dispatcher has branches for all four. The existing `FFmpegEngine`
compatibility methods now route reverse, image-sequence encoding, subtitle burn-in
and loudness normalization into `NativeMediaOperations`; there is no Kotlin/FFmpegKit
or shell-process fallback for these calls.

## Capability policy

The native capability response deliberately continues to report all four operations
as `false`. Do not change those flags until the real-runtime tests below pass. Filter
presence alone is not sufficient evidence of an application operation.

## Implementation notes and risks to validate

### Reverse video/audio
- Uses FFmpeg decode/filter/encode with `reverse` and optional `areverse`.
- Has a 256 MiB preflight memory budget for the decoded range.
- The Kotlin wrapper now honors the caller's explicit audio-track selection.
- C++ now treats a missing audio stream or a selected range wholly after a known
  audio-stream duration as a valid silent reverse instead of failing the video render.
- Validate ranges with unknown audio duration, non-zero stream start times, VFR,
  B-frames, speed changes, long-GOP inputs and cancellation.

### Image-sequence encoding
- Receives explicit ordered paths and presentation timestamps over JNI.
- The compatibility wrapper resolves the existing `%0Nd` frame-pattern call sites
  into a contiguous, zero-based frame descriptor and reads the first frame's size.
- Optional source audio is probed and attached only when the source has an audio stream.
- Validate missing frames, corrupt images, mixed frame sizes, odd dimensions,
  non-zero first timestamps, long sequences, audio offsets and cancellation.

### Subtitle burn-in
- Uses the FFmpeg subtitles/libass filter with an app-private font directory.
- Kotlin stages SAF input and subtitle URIs before native execution.
- Validate ASS/SSA styling, font fallback, paths with special characters, subtitle
  files without video, missing libass, source audio preservation and cancellation.

### Loudness normalization
- Uses the FFmpeg `loudnorm` filter and AAC encoding.
- C++ stream-copies video and subtitle streams while processing audio.
- Validate LUFS/true-peak output, silence, clipping, mono/multichannel input,
  metadata, unsupported containers and cancellation.

## Instrumentation coverage added

`FFmpegIntermediateEncodeInstrumentationTest.kt` now includes real-runtime tests for:

- reverse video/audio;
- a reverse range after the source audio has ended (video-only output);
- image-sequence encoding with source audio;
- subtitle burn-in;
- loudness normalization preserving video and producing processed audio.

These tests are present but **have not yet been reported passing**. The native
validation workflow must download and reuse the already locked FFmpeg ABI artifacts;
it must not rebuild FFmpeg ABI packages.

## Acceptance gates

Each operation must pass on the real FFmpeg 9.0.2 runtime:

1. Android instrumentation happy-path test with a checked-in fixture.
2. Video-only/audio-bearing variants where applicable.
3. Invalid/missing/corrupt input tests.
4. Cancellation during native processing and cancellation-race cleanup.
5. Existing-destination preservation and overwrite tests.
6. Output probe verification (streams, dimensions, duration, sample rate/channel layout).
7. Repeated-run native resource-release test.
8. All packaged ABI CMake compile and runtime smoke checks.

The four-operation milestone is complete only when all acceptance gates pass, the
capability response can safely be enabled for the tested operations, and existing
feature callers no longer rely on legacy Kotlin processing.
