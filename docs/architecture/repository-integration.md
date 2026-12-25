# Director X repository architecture

Director X is one Android application with one integrated application and engine architecture. The AssayFlux MOLI engine is the internal orchestration layer; it is not a second app or a parallel project tree.

## Canonical layout

| Responsibility | Canonical location |
|---|---|
| Android application and Alpha-derived UI/UX | `app/` |
| Portable orchestration core | `engine/core/` |
| Host-only runtime and process adapters | `engine/host/` |
| Android JNI and platform adapters | `app/src/main/cpp/jni/`, `app/src/main/cpp/core/` |
| Engine tests | `tests/engine/` |
| Shared product branding and visual assets | `Assets/Branding/` |
| Model artifacts and metadata | `Assets/Models/` |
| Upstream source snapshots | `third_party/` |
| Architecture, integrations, development and security docs | `docs/` |
| Vendor licence texts | `Licences/Upstream/` |\n| Per-tool notices | `Notices/Upstream/<tool>/` |\n| Per-tool acknowledgements | `Acknowledgements/Upstream/<tool>/` |\n| Memory management, telemetry and prediction | `MAAM/` |

## Integration boundaries

- One Director X application entry point and product identity.
- The internal AssayFlux MOLI engine is shared infrastructure behind application-level job APIs, not a second product surface. MAAM is the single memory subsystem.
- Android builds compile only the portable engine core and Android-safe in-process adapters.
- POSIX process runners, command-backed workers, systemd units and Python host tooling remain host-only.
- `third_party/` retains upstream project boundaries, revisions and build metadata. Presence does not mean runtime readiness.
- Model files are grouped by purpose under `Assets/Models/`; branding is grouped under `Assets/Branding/`.
- Licence texts are grouped by upstream vendor under `Licences/Upstream/`; each tool has its own notice and acknowledgement record. All memory management and prediction belong under `MAAM/`.

## Memory subsystem\n\n`MAAM/` is the canonical home for memory assessment, prediction, allocation, management, platform integration and model assets. Do not duplicate the memory governor. Relocate implementation files only after updating every source, build, JNI, package, test and CI reference.\n\n## Runtime readiness

The Android JNI bridge currently provides engine diagnostics and a descriptive worker catalogue. A complete typed job lifecycle, concrete Android worker registration, cancellation/progress/result delivery and adapter-level acceptance tests remain required before workers can be advertised as available.

The direct FFmpeg JNI target remains diagnostic-only for any ABI without all required shared libraries and configured headers. Host process adapters are not Android-ready. FFmpegKit AAR integration has been removed; remaining Kotlin FFmpegKit call sites are migration debt until replaced and parity-tested.

## Next integration sequence

1. Complete the typed Android job lifecycle and ownership model.
2. Register Android-safe workers incrementally with real adapters and acceptance tests.
3. Complete direct FFmpeg JNI operations and SAF/MediaStore descriptor I/O.
4. Integrate each upstream project only when pinned source, licence, build and runtime validation are complete.
5. Preserve the latest passing ABI artifacts; Android ABI builds remain manual and are not run as part of this layout migration.

Do not infer runtime readiness from a source directory, catalogue entry, model checkpoint or placeholder JNI stub.
