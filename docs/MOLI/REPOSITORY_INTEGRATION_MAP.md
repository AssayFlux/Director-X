# MOLI to Gamma repository integration map

This document records the verified placement of MOLI components in Director X Gamma. Gamma's existing repository layout is canonical; MOLI components are relocated or adapted into it rather than kept as a second application-shaped tree.

## Current placement

| MOLI source | Gamma destination | Current state and rule |
|---|---|---|
| `moli/Assets/**` | `Assets/MOLI/**` | Already mirrored exactly at Git blob/tree level. Keep the Gamma asset path canonical. |
| `moli/docs/**` | `docs/MOLI/**` | Mirrored into Gamma docs, with the integration map and security/worker docs maintained there. The original nested copy is retained temporarily for provenance. |
| `moli/.github/workflows/**` | `.github/workflows/**` | Gamma-specific workflows live at the repository root. They must use Gamma branch/path filters and Gamma paths; never copy standalone `main`-branch triggers unchanged. |
| Granite model tools | `tools/moli/models/**` | Relocated into Gamma tools. Export paths point to `Assets/MOLI/Models/GraniteTTM`; the root workflow is `.github/workflows/moli-granite-ttm-onnx-export.yml`. |
| Upstream audit tooling | `tools/moli/audit_upstream.py` | Relocated into Gamma tools. Audit the root `third_party` dependency tree, not the nested MOLI mirror. |
| `moli/third_party/**` | `third_party/**` | Upstream source trees have been copied into Gamma's root dependency hierarchy; root `.gitmodules` paths now point there. Preserve the nested source until the root tree, submodules, CMake references, notices and audits are validated, then remove the duplicate in a separate verified cleanup. |
| MOLI licence notices | `LICENSES/MOLI/**` | Centralized in Gamma's license inventory. A source mirror is not proof of shipping eligibility; review each project's licence and transitive notices before enabling it. |
| `moli/include/moli/**` | `app/src/main/cpp/moli/include/moli/**` | Public headers are staged in the Android native tree. Host-only interfaces may remain present but must not be linked into the APK. |
| `moli/src/engine.cpp`, `moli/src/memory_manager.cpp` | `app/src/main/cpp/moli/src/**` | Android-portable engine and memory manager are staged. The Android memory implementation has platform-specific behavior and must not be overwritten blindly by host code. |
| Host worker sources | `moli/src/**` host target | Keep POSIX process runner and command-backed workers host-only until equivalent Android adapters exist. |
| MOLI host tests | `tests/moli/**` | Relocated into Gamma's root test hierarchy. Retain host test coverage and keep test fixture paths aligned with Gamma. |
| Android integration tests | `app/src/test/**`, `app/src/androidTest/**` | Add Kotlin/JNI/SAF/device tests in the existing Android test source sets. |

## Verified integration boundaries

- `Assets/MOLI` and `moli/Assets` have matching file and directory object hashes.
- `docs/MOLI` contains the MOLI documentation in Gamma's docs hierarchy.
- Root `third_party` contains the upstream dependency hierarchy, including the full FFmpeg source tree at `third_party/Media/Codecs/FFmpeg`. This source tree is not itself an Android ABI build or packaged runtime.
- Root `.gitmodules` uses root `third_party` paths for the MOLI upstream submodules.
- Gamma workflows include the Android validation, MOLI host-engine CI, MOLI security analysis and Granite model export workflow.
- The Android CMake target compiles only the portable engine and memory manager from `app/src/main/cpp/moli`. The host process runner and path-based command workers are not Android-ready.
- Gamma's direct FFmpeg JNI library remains diagnostic-only for an ABI until the six pinned FFmpeg shared libraries and configured headers are available and validated for that ABI.
- FFmpegKitNext must remain until native parity is demonstrated and all Kotlin callers have migrated.

## Safe remaining sequence

1. Validate the root upstream tree with `tools/moli/audit_upstream.py --root third_party --strict`; confirm actual tracked files, pinned revisions, submodule initialization and all 25 project directories. Directory presence alone is not a source build or security audit.
2. Update and run host CMake/CTest and sanitizer workflows using the relocated `tests/moli` fixtures.
3. Consolidate duplicate `moli/third_party`, `moli/docs`, `moli/Assets`, `moli/tests` and `moli/tools` copies only after every reference and required file is confirmed at its Gamma destination.
4. Port FFmpeg and ORBIT worker behavior to in-process Android APIs: native FFmpeg C/JNI, SAF/MediaStore descriptors, bounded payloads, cancellation and explicit lifecycle handling. Do not reuse shell-command execution or arbitrary filesystem paths.
5. Connect Kotlin application use cases to MOLI typed jobs, events, results, cancellation and worker capability reporting.
6. Register a worker as `ready` only after its Android adapter, required ABI/model assets, initialization and self-tests pass.
7. Run Android Gradle unit tests, native CMake builds and device tests. Preserve the latest passing ABI artifacts; ABI builds remain manual and must not run automatically.
8. Remove FFmpegKitNext only after all required operations pass parity tests and no Kotlin references remain.

## Non-goals and safety gates

- A 25-project catalogue is not proof that all 25 projects are compiled, linked, packaged or available at runtime.
- Do not import Linux/systemd/Python command execution into the Android app process.
- Do not advertise placeholder JNI stubs or unregistered worker codenames as available capabilities.
- Do not treat Granite's memory forecast as authoritative for hard resource admission; deterministic memory limits remain authoritative.
