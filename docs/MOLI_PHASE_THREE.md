# MOLI Phase 3 — CHROMA and DENOISE

This phase registers the final two Android-hosted MOLI workers in the native
ToolRegistry and dispatches them through the same JNI host bridge used by
PIXEL, VOX, VISION, TRACK, FLOW and UPSCALE.

## DENOISE

- Accepts a SAF `content://` or app-private `file://` URI.
- Uses the existing `NoiseReductionEngine` (DeepFilterNet when available,
  otherwise its measured spectral-gate backend).
- Supports LIGHT, MODERATE, AGGRESSIVE and SPECTRAL_GATE modes.
- Treats only `NoiseReductionOutcome.APPLIED` as success. NO_OP, UNAVAILABLE
  and FAILED are surfaced as worker failures; an unchanged input is never
  presented as a denoised artifact.
- Copies the measured output to a unique app-cache destination through a
  same-directory partial file, fsync and rename. Returns measured SNR values,
  improvement, profile, byte count and output path.

## CHROMA

- Validates normalized RGB key colour, similarity, smoothness and spill values.
- Returns a source-bound, non-destructive `EffectType.CHROMA_KEY` descriptor
  with the parameter names consumed by the existing
  `EffectBuilder.CHROMA_KEY` GPU renderer.
- `rendered=false` is intentional: this MOLI worker prepares a clip effect
  for the Director X timeline/render pipeline; it does not independently
  render or publish a replacement video. A caller must apply the returned
  descriptor to the clip's effect stack and use the normal Media3 export path.

## Native integration

Both codenames are registered as native `AndroidHostWorker` tools, included
in native worker availability checks, assigned explicit memory admission
estimates, and dispatched by `MoliMediaOrchestrator.executeNativeWorker`.
Progress and cancellation use the existing JNI bridge.

## Verification status

Source integration is committed on Gamma. Android Gradle/NDK compilation,
unit/instrumentation tests, model-backed audio processing and physical-device
verification must still be run in an Android build environment. The CHROMA
descriptor contract is not evidence of a rendered export; the standard editor
render pipeline remains responsible for that final operation.
