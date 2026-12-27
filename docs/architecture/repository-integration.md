# Director X repository architecture

Director X is one Android application with one integrated application and engine architecture. The AssayFlux MOLI engine is the internal orchestration layer; it is not a second app or a parallel product tree.

## Canonical layout

| Responsibility | Canonical location |
|---|---|
| Android application and Alpha-derived UI/UX | `app/` |
| Portable orchestration core | `engine/core/` |
| Host-only runtime and process adapters | `engine/host/` |
| Android JNI and platform adapters | `app/src/main/cpp/jni/`, `app/src/main/cpp/core/` |
| Memory assessment, prediction, allocation and management | `MADAM/` |
| Shared product branding and visual assets | `Assets/Branding/` |
| Memory prediction model and tools | `MADAM/models/`, `MADAM/tools/` |
| Upstream source snapshots | `third_party/` |
| Architecture, integrations, development and security docs | `docs/` |
| Project and upstream licence texts | `Licences/` |
| Per-tool notices | `Notices/Upstream/<tool>/` |
| Per-tool acknowledgments | `Acknowledgements/Upstream/<tool>/` |

## Integration boundaries

- One Director X application entry point and product identity.
- The internal AssayFlux MOLI engine is shared infrastructure behind application-level job APIs, not a second product surface.
- MADAM is the single owner of memory telemetry, forecasting, admission, allocation, pressure response, trimming, diagnostics and tests.
- Android Gradle source sets include MADAM's Android policies and tests. The Android and host CMake targets both compile the same MADAM native memory governor.
- The orchestration layer consumes MADAM's memory admission API; it does not own a duplicate memory manager.
- POSIX process runners and command-backed host adapters remain host-only.
- `third_party/` retains upstream project boundaries, revisions and build metadata. Presence does not mean runtime readiness.
- Granite TTM-R2 forecasting is advisory only. Live OS telemetry and deterministic admission remain authoritative.

## MADAM ownership

- `models/GraniteTTM/` — pinned model checkpoint and inference contract.
- `tools/` — export, inference, telemetry sampling and model-contract tests.
- `native/` — portable C++ memory snapshot, governor, reservations and native tests.
- `platform/android/` — Android memory budgets, cache policies, trim dispatch and process-exit diagnostics.
- `tests/android/` — JVM tests for MADAM Android policies and diagnostics.

Existing Kotlin package names remain compatible with current app call sites while their source ownership is MADAM. Do not duplicate these implementations in `app/` or `engine/core/`.

## Runtime readiness

The Android JNI bridge has a typed job lifecycle: MoliEngineBridge attaches the Android host dispatcher, begins/runs/finishes jobs, polls structured step events, forwards worker progress, requests cooperative cancellation and bounds active-plus-waiting submissions. Kotlin dispatches concrete Android adapters through MoliMediaOrchestrator; job execution is serialized at the Kotlin boundary until native scheduling owns concurrency.

Concrete Android host adapters currently cover PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA and DENOISE, plus GRANITE_EDIT/SCENE/BEAT paths handled by the Phase 2 host and WAVE audio processing. Native MOLI Android workers documented as registered are LENS (only when the direct FFmpeg runtime is linked), SCRIBE and WAVE. The catalogue is broader than the set of registered native workers: a catalogue identity alone is not proof of an executable adapter. Native job lifecycle events are available to Kotlin callbacks, but user-visible editor progress and granular progress for direct native media operations remain integration work.

The direct FFmpeg JNI target is deliberately diagnostic-only for an ABI that lacks the complete required shared-library set and matching configured headers. The Kotlin FFmpeg facade has migrated away from FFmpegKit to typed NativeMediaBridge calls, but this does not mean the Android FFmpeg runtime has been promoted for every ABI. Host process adapters remain host-only. SAF-backed descriptors and cancellation are supported by the current native media path; operation-level progress, stable error mapping and atomic output promotion remain open work.

## Next integration sequence

1. Finish routing the remaining application media operations through typed MOLI jobs where that improves validation, admission, cancellation and lifecycle consistency; retain direct typed native-media calls where routing would add no safety or functional value.
2. Add typed FORGE and further Android worker adapters only alongside concrete input/output schemas, availability reasons, resource declarations and cancellation behavior.
3. Surface native job lifecycle and media-operation progress in editor UI without blocking the main thread; map native failures to stable user-actionable categories.
4. Complete subtitle conversion semantics (reject unsupported embedded subtitle codecs or explicitly transcode them) and atomic output promotion.
5. Promote direct FFmpeg shared libraries and matching configured headers per ABI only after the manual build manifest, licensing review and device acceptance are complete.
6. Integrate additional upstream projects only when pinned source, licence, build and runtime readiness are established.

Do not infer runtime readiness from a source directory, catalogue entry, model checkpoint or placeholder JNI stub. Distinguish registered workers, Android host adapters, diagnostic-only builds and device-accepted capabilities in every capability report.
