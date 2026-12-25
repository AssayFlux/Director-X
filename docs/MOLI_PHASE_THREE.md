# MOLI Phase 3 — CHROMA and DENOISE

This phase registers the final two Android-hosted MOLI workers in the native
ToolRegistry and dispatches them through the same JNI host bridge used by
PIXEL, VOX, VISION, TRACK, FLOW and UPSCALE.

## DENOISE

- Accepts a SAF `content://` or app-private `file://` URI.
- Uses the existing `NoiseReductionEngine` (DeepFilterNet when available,
  otherwise its measured spectral-gate backend).
- Supports LIGHT, MODERATE, AGGRESSIVE and SPECTRAL_GATE modes.
- `APPLIED` returns a measured output artifact. `NO_OP` is a successful,
  unchanged result with no output path. `UNAVAILABLE` and `FAILED` are surfaced
  as failures; an unchanged input is never presented as a denoised artifact.
- Copies the measured output to a unique app-cache destination through a
  same-directory partial file, fsync and rename. Returns measured SNR values,
  improvement, profile, byte count and output path.

## CHROMA

- Runs the existing five-frame RGB histogram auto-colour analysis through
  `AiFeatures.autoColorCorrect` and rejects low-confidence analysis.
- Converts only meaningful brightness, contrast, saturation and temperature
  recommendations into the existing Media3 `EffectBuilder` parameter contract;
  values are clamped to the renderer's supported ranges.
- `rendered=false` is intentional: CHROMA returns non-destructive clip-effect
  descriptors. The editor must apply those descriptors as a project transaction
  and use the normal Media3 export path; this worker does not publish a video.

## Native integration

Both codenames are registered as native `AndroidHostWorker` tools, included
in native worker availability checks, assigned explicit memory admission
estimates, and dispatched by `MoliMediaOrchestrator.executeNativeWorker`.
The Android host catalogue exposes Phase 3 readiness; DENOISE is gated on the
FFmpeg audio decode/encode runtime while CHROMA uses the built-in analysis path.
Progress and cancellation use the existing JNI bridge.

## Verification status

Source integration is committed on Gamma. Android Gradle/NDK compilation,
unit/instrumentation tests, model-backed audio processing and physical-device
verification must still be run in an Android build environment. The CHROMA
descriptor contract is not evidence of a rendered export; the standard editor
render pipeline remains responsible for that final operation.
