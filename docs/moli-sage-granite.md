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

The native GRANITE Tool remains a bounded least-squares fallback over available-memory telemetry. It returns current and predicted available bytes, ratios, estimated bytes/second, horizon, risk band, fit R-squared, observation window and a confidence value derived from fit quality and sample coverage. It validates monotonic timestamps, consistent capacity and a maximum 24-hour window; it does not read arbitrary paths or modify admission policy.

The pinned IBM Granite TTM-R2 checkpoint is a separate model backend. Android now includes an optional ONNX Runtime adapter under MADAM: an owner-supplied ONNX export and manifest are verified against the pinned revision/checkpoint digest and ONNX checksum before installation into app-private storage. When present, the application samples aggregate OS memory counters at a fixed cadence, keeps a bounded in-memory context window, and exposes the TTM forecast as advisory data. If the model is absent or invalid, the existing native trend forecaster remains available. Native live memory admission remains the only enforcement mechanism.

The manual `.github/workflows/granite-ttm-export.yml` workflow builds and validates the ONNX export and stores it as a short-retention Actions artifact; it does not package the model into the APK. Model-weight redistribution/commercial rights remain under review. Do not ship model weights until that review and target-device latency, peak-memory and forecast-error acceptance are complete.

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
