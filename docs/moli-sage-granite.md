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
schema/contract path. The current planner does not automatically bind one
worker's output into another worker's input; composite workflows must provide
the downstream inputs explicitly. This avoids silently assuming data contracts
that individual engines do not guarantee.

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
ratios, estimated bytes/second, horizon, risk band, and a conservative
confidence indicator. It checks cancellation while validating samples and
uses a fixed 4 MiB admission estimate. It does not read arbitrary paths, collect
private application data, or modify memory admission policy.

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
