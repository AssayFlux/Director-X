# MOLI to Gamma repository integration map

Gamma's repository layout is canonical. MOLI's application assets, docs, workflows, tests, tools, deployment files, licences and upstream dependencies are integrated into Gamma's existing directories. Host C++ code is separated from Android-native code.

## Canonical destinations

| MOLI component | Gamma destination | Integration status |
|---|---|---|
| Application assets | `Assets/MOLI/**` | Migrated; nested asset copy removed. |
| Documentation and security guidance | `docs/MOLI/**` | Migrated; nested docs copy removed. |
| GitHub Actions | `.github/workflows/moli-*.yml` | Gamma-adapted engine CI, CodeQL and Granite export workflows use root paths. |
| Dependabot | `.github/dependabot.yml` | Merged into Gamma root configuration for Actions and `tools/moli/models`. |
| Upstream projects | `third_party/**` | Canonical root tree for all 25 upstream projects, including FFmpeg. Nested mirror and nested `.gitmodules` removed; root `.gitmodules` owns the seven submodule paths. |
| Licences and notices | `LICENSES/MOLI/**` | Centralized; nested licence tree removed. |
| Host tests | `tests/moli/**` | Migrated; `native/moli-host/CMakeLists.txt` compiles these root fixtures. |
| Host tools | `tools/moli/**` | Upstream audit and Granite export/runtime tooling migrated. |
| Host deployment | `deploy/moli/**` | Systemd worker hardening configuration migrated. |
| Android-portable public APIs | `app/src/main/cpp/moli/include/moli/**` | Dedicated Android header tree; excludes POSIX process interfaces. |
| Android-portable engine sources | `app/src/main/cpp/moli/src/**` | Android engine and memory manager compiled by the app's native CMake project. |
| Host engine and workers | `native/moli-host/include/**`, `native/moli-host/src/**` | Canonical host-side C++20 engine, memory manager, POSIX runner, FFmpeg/ORBIT and command worker implementations. |

## Current source boundary

- `native/moli-host/CMakeLists.txt` is the host build entry point. It consumes root `third_party` and `tests/moli`.
- `app/src/main/cpp/CMakeLists.txt` builds the Android-portable engine from `app/src/main/cpp/moli` and uses the same root nlohmann-json dependency.
- The old root `moli/` source directory is a temporary migration mirror. It must not remain a second build source; remove it only after host CI validates `native/moli-host` and all remaining references have been migrated.
- The host process runner and command-backed workers are not Android-ready and must not be linked into the APK.

## Verified integration boundaries

- Root `third_party/Media/Codecs/FFmpeg` contains the upstream FFmpeg source. Do not create a second FFmpeg source copy under the Android module.
- Root `.gitmodules` aligns with root `third_party`; nested MOLI submodule metadata and duplicate upstream tree have been removed.
- The Android CMake project uses the canonical root nlohmann-json header; its Android-local duplicate has been removed.
- The direct FFmpeg JNI library remains diagnostic-only for an ABI until all required shared libraries and configured headers are present and validated.
- FFmpegKitNext must remain until native parity is demonstrated and all Kotlin callers have migrated.

## Next integration sequence

1. Validate `native/moli-host` with Release build, CTest, installed-package consumer and ASan/UBSan.
2. Remove the temporary root `moli/` source mirror after host CI passes and verify no references remain.
3. Port FFmpeg and ORBIT workers to Android in-process APIs: native FFmpeg C/JNI, SAF/MediaStore descriptors, bounded payloads, cancellation and lifecycle handling.
4. Connect Kotlin use cases to MOLI typed jobs, events, results, cancellation and truthful worker capability reporting.
5. Register workers as `ready` only after their Android adapters, required ABI/model assets, initialization and self-tests pass.
6. Run Android Gradle unit tests, native CMake builds and device tests. Preserve the latest passing ABI artifacts; ABI builds remain manual.
7. Remove FFmpegKitNext only after all required operations pass parity tests and no Kotlin references remain.

## Safety boundaries

- A 25-project catalogue is not proof that all projects are compiled, linked, packaged or available at runtime.
- Do not import Linux/systemd/Python command execution into the Android app process.
- Do not advertise placeholder JNI stubs or unregistered worker codenames as available capabilities.
- Granite's memory forecast is advisory only; deterministic live memory checks remain authoritative.
