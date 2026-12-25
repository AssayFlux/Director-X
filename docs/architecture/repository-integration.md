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
| Vendor licences and notices | `LICENSES/Upstream/` |

## Integration boundaries

- One Director X application entry point and product identity.
- The engine is shared infrastructure behind application-level job APIs, not a second product surface.
- Android builds compile only the portable engine core and Android-safe in-process adapters.
- POSIX process runners, command-backed workers, systemd units and Python host tooling remain host-only.
- `third_party/` retains upstream project boundaries, revisions and build metadata. Presence does not mean runtime readiness.
- Model files are grouped by purpose under `Assets/Models/`; branding is grouped under `Assets/Branding/`.
- Licence files are grouped by upstream vendor under `LICENSES/Upstream/`.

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
