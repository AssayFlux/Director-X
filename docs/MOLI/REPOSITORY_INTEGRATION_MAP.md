# MOLI to Gamma repository integration map

Gamma's repository layout is canonical. MOLI application assets, docs, workflows, tests, tools, deployment files, licences and upstream dependencies have been relocated into Gamma's existing directories. The remaining `moli/` directory is deliberately limited to the host C++ engine source and its CMake build.

## Completed filesystem migration

| MOLI source | Canonical Gamma destination | Status |
|---|---|---|
| `moli/Assets/**` | `Assets/MOLI/**` | Migrated; nested asset copy removed after verifying the destination, including the model directory. |
| `moli/docs/**`, `moli/README.md`, `moli/SECURITY.md`, `moli/android/README.md` | `docs/MOLI/**` | Migrated; nested documentation copies removed. |
| `moli/.github/workflows/**` | `.github/workflows/moli-*.yml` | Gamma-specific CI, security and Granite export workflows use root paths and the Gamma branch. |
| `moli/.github/dependabot.yml` | `.github/dependabot.yml` | Merged into Gamma's root Dependabot configuration for Actions and `tools/moli/models`. |
| `moli/third_party/**` | `third_party/**` | Consolidated at the repository root. Nested copy and nested `.gitmodules` removed. Root `.gitmodules` is authoritative for all seven submodule paths. |
| `moli/LICENSE`, `moli/LICENSES/**` | `LICENSES/MOLI/**` | Centralized; the nested licence tree is removed. |
| `moli/tests/**` | `tests/moli/**` | Migrated; host CMake now compiles the root test fixtures. |
| `moli/tools/**` | `tools/moli/**` | Host audit and Granite model tooling are in Gamma's root tools hierarchy. |
| `moli/deploy/**` | `deploy/moli/**` | Host systemd hardening configuration is in Gamma's deployment hierarchy. |
| `moli/include/moli/**` | `app/src/main/cpp/moli/include/moli/**` for Android-portable APIs | Android compile-time headers are staged separately from host-only process interfaces. |
| `moli/src/engine.cpp`, `moli/src/memory_manager.cpp` | `app/src/main/cpp/moli/src/**` for Android | Android-portable engine and memory manager are compiled from Gamma's Android native tree. |

## Remaining host source boundary

The remaining `moli/` directory contains the host CMake project, public host headers, host implementation sources and its local build ignore rules. Its CMake build now consumes:

- `third_party/Core/Serialization/nlohmann-json/single_include` for the canonical JSON dependency.
- `tests/moli/**` for the host test suite.
- Root `third_party/**` for the 25 upstream source mirrors.

The Android CMake project compiles only the portable MOLI engine and memory manager from `app/src/main/cpp/moli`. It does not compile POSIX process launching or command-backed workers.

## Verified integration boundaries

- The root upstream catalogue includes FFmpeg at `third_party/Media/Codecs/FFmpeg`; do not create another FFmpeg source copy under the Android module.
- Root `.gitmodules` paths align with root `third_party`. The stale nested `moli/.gitmodules` and `moli/third_party` tree have been removed to prevent checkout conflicts.
- The Android CMake project uses the canonical root nlohmann-json header rather than a second Android-local copy.
- Host FFmpeg and ORBIT workers still use process execution and filesystem paths. They are not Android-ready.
- Gamma's direct FFmpeg JNI library remains diagnostic-only for an ABI until all required shared libraries and configured headers are present and validated.
- FFmpegKitNext must remain until native parity is demonstrated and all Kotlin callers have migrated.

## Next integration sequence

1. Verify the consolidated root submodules and all 25 upstream directories with the read-only audit; then validate host CMake/CTest and ASan/UBSan.
2. Finish consolidating any remaining duplicate vendored headers and remove only copies with verified root replacements.
3. Port FFmpeg and ORBIT workers to in-process Android APIs: native FFmpeg C/JNI, SAF/MediaStore descriptors, bounded payloads, cancellation and lifecycle handling.
4. Connect Kotlin application use cases to MOLI typed jobs, events, results, cancellation and worker capability reporting.
5. Register a worker as `ready` only after its Android adapter, required ABI/model assets, initialization and self-tests pass.
6. Run Android Gradle unit tests, native CMake builds and device tests. Preserve the latest passing ABI artifacts; ABI builds remain manual and must not run automatically.
7. Remove FFmpegKitNext only after all required operations pass parity tests and no Kotlin references remain.

## Safety boundaries

- A 25-project catalogue is not proof that all projects are compiled, linked, packaged or available at runtime.
- Do not import Linux/systemd/Python command execution into the Android app process.
- Do not advertise placeholder JNI stubs or unregistered worker codenames as available capabilities.
- Granite's memory forecast is advisory only; deterministic live memory checks remain authoritative.
