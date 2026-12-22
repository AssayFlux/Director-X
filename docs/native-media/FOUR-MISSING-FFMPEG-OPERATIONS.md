# Four Missing Native FFmpeg Operations

Status: implementation work in progress on Beta. FFmpeg remains pinned to 9.0.2.
This document is a contract and test plan; it does not claim the four operations are implemented.

## Alpha behavior to preserve

The Alpha implementation is the behavioral reference:

| Operation | Alpha behavior |
|---|---|
| Reverse | Apply `reverse` to video and `areverse` to audio when audio exists; preserve video-only inputs; honor optional trim bounds. |
| Image sequence | Encode the generated frame sequence at the requested 1–120 fps, map video from the sequence, retain optional source audio, encode audio as AAC, and stop at the shorter stream. |
| Subtitle burn-in | Burn ASS/SSA subtitles into video using the FFmpeg subtitles/libass filter and Android system font fallback directory; copy audio; explicitly select a video encoder. |
| Loudness normalization | Apply single-pass EBU R128 `loudnorm=I=<target>:TP=<truePeak>:LRA=11`; copy video and re-encode audio. |

The Beta typed request models already exist for these operations. The current JNI bridge and
`NativeMediaEngineImpl` do not yet implement or dispatch them.

## Native implementation requirements

1. Implement processing in C++ against the pinned FFmpeg 9.0.2 C API. Do not shell out to an
   FFmpeg executable and do not reintroduce FFmpegKit.
2. Keep JNI as parameter/result transport. The C++ operation owns decode, filter, encode,
   mux, cancellation checks and output finalization.
3. Keep Kotlin limited to request validation, Android URI permission/staging, temporary output
   management, and presentation of job events.
4. Every operation writes to a unique temporary output and publishes it only after the muxer
   trailer succeeds and output validation passes.
5. Every long-running read/decode/filter/encode loop checks the job cancellation token.
6. FFmpeg objects use the RAII wrappers in `app/src/main/cpp/core/ffmpeg_raii.h`. Native
   exceptions must be caught before crossing JNI.
7. Do not silently fall back to Kotlin, Media3, or an external process.
8. Report capability only when the operation implementation is linked and tested. The mere
   presence of `reverse`, `areverse`, `subtitles`, or `loudnorm` filters is not sufficient.

## Operation-specific acceptance

### Reverse video/audio
- Decode and reverse video presentation order.
- Reverse audio samples in time when an audio stream exists.
- Preserve video-only support.
- Honor trim start/end and positive playback speed semantics from the typed request.
- Preserve orientation, dimensions, frame cadence, audio sample rate/channel layout and
  reasonable A/V synchronization.
- Avoid unbounded decoded-frame accumulation. Use a bounded strategy or explicit preflight
  budget and fail with a structured resource-limit error rather than risking process OOM.

### Image-sequence encoding
- Consume the exact ordered frame descriptor and presentation timestamps.
- Reject missing, unreadable, inconsistent-size or invalid image frames.
- Produce monotonic timestamps at the requested frame rate without silently dropping
  descriptor frames.
- If an audio descriptor is supplied, honor its offset and optional duration, encode a
  supported audio stream, and define output duration as the shorter valid stream as in Alpha.
- Support cancellation and remove incomplete temporary output.

### Subtitle burn-in
- Accept validated ASS/SSA subtitle files.
- Use the subtitles/libass filter only when the pinned runtime was built with it.
- Preserve source audio by stream-copy where the output container permits it.
- Fail clearly when the filter or required font configuration is unavailable.
- Escape/quote paths through a tested filter-option builder; never concatenate unchecked
  user paths into a filter expression.

### Loudness normalization
- Preserve video by stream-copy.
- Decode, filter and encode audio with the Alpha single-pass loudnorm parameters.
- Preserve metadata where supported and validate that the result contains audio and video
  streams as expected.
- Handle inputs with no audio as a structured unsupported-input failure.

## Test matrix

Each operation needs:
- native happy-path instrumentation test using a checked-in fixture;
- video-only/audio-bearing variants where applicable;
- malformed/missing-input test;
- cancellation during processing;
- existing-destination preservation and overwrite tests;
- output probe test (stream types, dimensions, duration, sample rate/channel layout);
- repeated-run resource-release test;
- all-ABI compile and runtime smoke test.

The four-operation milestone is complete only when the JNI operations are dispatched by the
typed engine, all acceptance tests pass, the FFmpeg 9.0.2 Android ABI package is validated,
and no legacy Kotlin processing fallback is used.
