# MOLI Phase 3: CHROMA and DENOISE

Phase 3 completes the Android host-worker set. Both codenames are registered as native
MOLI `Tool` adapters in `moli_bridge.cpp` and dispatch through JNI into
`MoliMediaOrchestrator.executeNativeWorker`. The Android implementations are
`MoliPhaseThreeWorkerHost` and reuse the editor's existing engines.

## CHROMA

- Input: `uri`, a `content://` or `file://` media URI.
- Backend: `AiFeatures.autoColorCorrect`, which samples five frames and computes
  brightness, contrast, saturation, temperature, and confidence from RGB histograms.
- Output: a non-destructive `clip_effect_descriptors` result. Its `effects`
  array uses the existing `BRIGHTNESS`, `CONTRAST`, `SATURATION`,
  and `TEMPERATURE` names and `value` parameter expected by
  `EffectBuilder`. Values are bounded to the renderer's accepted ranges and
  negligible changes are omitted.
- `rendered` is always false: CHROMA analyzes and proposes project effects; it does
  not silently export or mutate an editor project. A downstream caller may apply returned effects through the normal undoable editor
  transaction path; this worker itself does not mutate project state.
- Analysis below 0.1 confidence fails explicitly. Cancellation is checked between
  sampled frames and is propagated rather than converted into a neutral correction.

## DENOISE

- Input: `uri` and optional `mode`: `LIGHT`, `MODERATE`,
  `AGGRESSIVE`, or `SPECTRAL_GATE`.
- Backend: `NoiseReductionEngine.processAudio`. DeepFilterNet 3 is used when its
  Android runtime is present; otherwise the engine uses its spectral-gate fallback.
  Both paths require the FFmpeg decode/encode runtime.
- A `NO_OP` (no measurable SNR improvement) is a successful, unchanged result
  with no artifact. `UNAVAILABLE` and `FAILED` remain failures and never
  masquerade as successful output.
- Only `APPLIED` produces an M4A artifact. It is copied in cancellation-aware
  64 KiB chunks into app-private cache staging, capped at 1 GiB, fsynced, and atomically
  renamed before its path and measured SNR values are returned. Failed publication
  removes both staging and destination files.

## Runtime and validation

- Native registry codenames: `CHROMA` and `DENOISE`.
- Native host memory estimates: 128 MiB for CHROMA and 256 MiB for DENOISE.
- Kotlin availability reports CHROMA ready and DENOISE ready only when FFmpeg is
  available. DeepFilterNet is an optional preferred backend, not a hard requirement.
- `MoliPhaseThreeWorkerContractTest` covers CHROMA result shape, meaningful-effect
  filtering, confidence rejection, and parameter bounds. Existing
  `NoiseReductionOutcomeTest` covers DENOISE no-op/unavailable semantics.

The returned DENOISE path is app-private cache output, not a MediaStore/SAF export.
A downstream export or project workflow must explicitly publish it to user-selected
storage. Android build, device, and native runtime acceptance remain separate release
checks and must not be inferred from source integration alone.
