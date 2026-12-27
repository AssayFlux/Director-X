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

The Android JNI bridge currently provides engine diagnostics and a descriptive worker catalogue. A complete typed job lifecycle, concrete Android worker registration, cancellation/progress/result delivery and adapter-level acceptance tests remain required before workers can be advertised as available.

The direct FFmpeg JNI target remains diagnostic-only for any ABI without all required shared libraries and configured headers. Host process adapters are not Android-ready. FFmpegKit AAR integration has been removed; remaining Kotlin FFmpegKit call sites are migration debt until replaced and parity-tested.

## Next integration sequence

1. Complete the typed Android job lifecycle and ownership model.
2. Register Android-safe workers incrementally with real adapters and acceptance tests.
3. Complete direct FFmpeg JNI operations and SAF/MediaStore descriptor I/O.
4. Integrate each upstream project only when pinned source, licence, build and runtime validation are complete.
5. Preserve the latest passing ABI artifacts; Android ABI builds remain manual and are not run as part of this layout migration.

Do not infer runtime readiness from a source directory, catalogue entry, model checkpoint or placeholder JNI stub.
