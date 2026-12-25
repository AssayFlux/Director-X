# MOLI SAGE and GRANITE

## SAGE planner

SAGE is registered as a native MOLI planner and is available through
`MoliMediaOrchestrator.runSagePlan`. Native requests use
`{"planner":"SAGE","goal":"...","inputs":{...}}`; the native bridge invokes
`Engine::run(job, sage_planner, cancellation)`, so the ordinary engine still
owns plan limits, schema validation, memory admission, progress and cancellation.

The first implementation is a deterministic local intent planner, not an LLM.
It supports conservative media-intent matching for transcription, subtitles,
reframing, stabilization, interpolation, upscaling, audio denoising, color
correction, image crop/resize, audio gain, media probing, timeline construction,
and export validation. Callers can bypass intent matching with an ordered
`requestedWorkers` list.

Each worker's exact input object must be supplied under
`workerInputs[CODENAME]`. SAGE does not infer or fabricate SAF URIs, file paths,
model consent, output destinations, or other capabilities. Every requested
worker must already be registered for the current build; for example, LENS,
ORBIT and FORGE remain unavailable when the verified FFmpeg runtime is absent.
A plan with missing or invalid worker inputs fails through the normal worker
schema/contract path. The planner supports the verified VOX-to-SCRIBE handoff: when VOX appears before
SCRIBE and explicit subtitle segments were not supplied, SAGE marks SCRIBE to
consume the preceding VOX result. SCRIBE accepts the timestamped start_ms/end_ms
segments emitted by VOX and publishes either SRT or WebVTT artifacts. Other worker outputs are
not implicitly wired; callers must provide downstream inputs explicitly.

The planner is cancellable, caps requests at 16 workers, removes duplicate
codenames while preserving order, and refuses an ambiguous goal rather than
guessing. The architecture leaves the JobPlanner contract unchanged so a
verified llama.cpp backend can replace the intent resolver later. No llama.cpp
runtime or model is bundled or claimed by this implementation.

## GRANITE telemetry forecaster

GRANITE is registered as the optional native Tool
`moli.memory.forecast` and exposed through
`MoliMediaOrchestrator.forecastMemoryPressure`. It accepts 3..256 chronological
samples containing integer `timestamp_ms`, `available_bytes`, and
`total_bytes`. The default forecast horizon is 60 seconds; callers may request
1 second through 1 hour. The warning threshold defaults to 12% available
memory.

The implementation uses bounded least-squares linear extrapolation over
available-memory telemetry. It returns current and predicted available bytes,
ratios, estimated bytes/second, horizon, risk band, fit R-squared, observation
window and a confidence value derived from fit quality and sample coverage.
Samples must have non-negative monotonic timestamps, a consistent total-memory
capacity and an observation window no longer than 24 hours. It checks
cancellation while validating samples and uses a fixed 4 MiB admission estimate.
It does not read arbitrary paths, collect private application data, or modify
memory admission policy.

GRANITE is advisory only. The existing MOLI memory admission controller remains
the enforcement mechanism and must continue to make the actual allow/deny
decision. The catalogue identifies the native trend forecaster accurately;
IBM Granite TTM-R2 and ONNX Runtime are not linked or included in this build.
A trained model backend remains a separate integration and validation task.

## Verification status

Source integration includes native registration, worker catalogue reporting,
SAGE planner dispatch through the existing Engine planner overload, Android
orchestrator entry points, and this contract documentation. Android/NDK
compilation, native unit tests, emulator/device execution, model-backend
validation, and end-to-end workflow acceptance have not been run in this
environment. Do not treat source integration as build or runtime verification.


## Expanded worker capability wiring

- TRACK now supports `mode=OBJECT` with normalized `center_x`, `center_y`,
  `region_width`, `region_height`, `start_ms`, `end_ms`, and `step_ms`.
  It uses the existing adaptive block-matching tracker and returns timestamped
  region keyframes. The default TRACK mode remains stabilization analysis.
- CHROMA supports `mode=AUTO_KEY`, which samples frame-edge background colour
  through AiFeatures and emits a `CHROMA_KEY` descriptor for the existing
  Media3 EffectBuilder shader. `mode=KEY` accepts explicit key RGB,
  similarity, smoothness and spill values. `AUTO_COLOR` remains the default.
  These descriptors are suggestions, not a hidden project mutation or render.
- DENOISE supports `media_kind=IMAGE` for still-image edge-preserving bilateral
  filtering (3x3 neighborhood, 8-megapixel decoded-pixel cap, PNG output).
  Audio remains the existing DeepFilterNet/spectral-gate FFmpeg path. The
  catalogue now reports image readiness separately from audio runtime readiness.
- SCRIBE can consume explicit caption segments or the immediately preceding VOX
  result when `use_previous_transcript=true`. The Android orchestrator also
  exposes `transcribeAndWriteSubtitles` for a direct VOX-to-SRT workflow.

WAVE supports bounded PCM16 WAV gain and peak normalization (target -12 to
0 dBFS, with a +24 dB amplification ceiling). Its native Tool also supports
operation=MIX by dispatching through the Android host to the streaming PCM16
mixer. It accepts 1..16 SAF sources, decodes them through the verified FFmpeg
runtime to 48 kHz stereo PCM16, applies per-track gain and offsets, normalizes
the peak, and enforces a 128 MiB output cap. SAGE routes mix-audio/multitrack
mix intents to WAVE MIX when callers supply each track's URI, gain and offset.
The Audio Mixer exposes a guarded bounce action only when the native WAVE Tool and verified direct FFmpeg runtime are available; it accepts up to 16 audible audio clips. It honors mute/solo, timeline offsets and track/clip gain; it refuses trimmed, retimed, reversed, faded, panned or audio-effect-processed clips rather than silently changing their sound or timing. The action runs the SAGE plan, atomically copies the validated result into durable app files, awaits the normal AUDIO-track media import (undo, preview rebuild and autosave), and publishes a separate WAV copy to the Android MediaStore audio collection. The project references the durable app-private file; MediaStore publication failure does not discard a successful timeline import. Resampling and general compressed-audio editing remain outside the PCM mixer contract.
SCRIBE now publishes SRT and WebVTT; ASS export and advanced word-level
alignment remain separate work. SAGE routes auto-caption intents through VOX
and then hands timestamped speech segments to SCRIBE. DENOISE's image path is a deterministic
edge-preserving spatial filter, not a neural image-restoration model.
