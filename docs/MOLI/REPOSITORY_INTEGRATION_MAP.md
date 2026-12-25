# MOLI to Gamma repository integration map

This document records the verified placement of MOLI components in the Director X Gamma repository. The objective is to integrate each component into Gamma's existing layout, not to preserve a second application-shaped repository under `moli/`.

## Placement rules

| MOLI source | Gamma destination | Integration rule |
|---|---|---|
| `moli/Assets/**` | `Assets/MOLI/**` | Already mirrored byte-for-byte at the Git blob/tree level. Keep one canonical app asset location. |
| `moli/docs/**` | `docs/MOLI/**` | Already mirrored byte-for-byte at the Git blob/tree level. Keep the Gamma documentation hierarchy. |
| `moli/.github/workflows/**` | `.github/workflows/**` | Use the Gamma-adapted workflows already at the repository root. Do not overwrite them with MOLI's standalone `main`-branch workflow files; preserve Gamma branch filters, path filters, permissions and build commands. |
| `moli/LICENSE`, `moli/third_party/**` notices | `LICENSES/MOLI/**`, `LICENSES/MOLI/UPSTREAM_LICENSES.md` | Keep notices in the repository's central license inventory; verify every redistributed upstream component before enabling it. |
| `moli/include/moli/**` | `app/src/main/cpp/moli/include/moli/**` for Android-portable public APIs | Keep a single Android compile-time header tree. Host-only process APIs must not leak into the Android target. |
| `moli/src/engine.cpp`, `moli/src/memory_manager.cpp` | `app/src/main/cpp/moli/src/**` | Already staged in the Android-native source tree. Keep Android-specific changes explicit and tested. |
| `moli/src/process_runner.cpp`, command-backed worker sources | Host-only MOLI target under `moli/` until replaced by Android adapters | These sources use POSIX process launching and filesystem paths. Do not compile them into the Android APK. |
| `moli/src/ffmpeg_workers.cpp`, `moli/src/orbit_worker.cpp` | Android-native worker adapters, after porting | Current implementations depend on the POSIX command runner and path-based I/O. Port to the native FFmpeg JNI/C API and SAF/MediaStore descriptor contracts before registering Android workers. |
| `moli/tests/**` | Existing MOLI host test target and Gamma CI | Keep host tests; add Android adapter/JNI tests in the app's existing test source sets. |
| `moli/tools/**` and `moli/deploy/**` | Root `tools/` and `deploy/` only when used by Gamma | Preserve host-only model/export/deployment tools outside the APK. Migrate paths and workflow references together. |
| `moli/third_party/**` | Root `third_party/MOLI/**` is the intended consolidated dependency location | Do not relocate until submodule paths, CMake references, audit scripts, CI paths and license references are updated atomically. Never remove the original tree before validation. |

## Verified current state

- `Assets/MOLI` and `moli/Assets` have matching file and directory object hashes.
- `docs/MOLI` and `moli/docs` resolve to the same Git tree object.
- Gamma already has MOLI-specific workflows at `.github/workflows/moli-engine-ci.yml` and `.github/workflows/moli-security.yml`. These are Gamma-adapted and are the canonical workflow files.
- The Android CMake target currently compiles the portable engine and memory manager from `app/src/main/cpp/moli`. It intentionally excludes process-runner and command-backed host workers.
- The root `.gitmodules` still names submodule paths below `moli/third_party`; a dependency-tree move therefore requires a coordinated submodule-path migration.
- The root `third_party/` currently contains the legacy `ffmpeg-kit-next` tree. Do not delete it until the direct native FFmpeg implementation is fully linked, exercised and all Kotlin callers have been migrated.

## Safe migration sequence

1. Keep already-identical assets and docs in their Gamma locations; do not create another copy.
2. Keep Gamma-adapted workflow files in `.github/workflows`; migrate any remaining standalone workflow only after reviewing its triggers and commands.
3. Inventory every upstream tree, Git submodule, pinned revision, licence, CMake reference and CI path before moving `moli/third_party` to the root dependency area.
4. Consolidate portable MOLI headers and sources into the Android native source tree, then update CMake in the same change. Retain host-only process and deployment code in a host target.
5. Implement Android worker adapters using in-process native APIs, bounded payloads, descriptor-based storage, cancellation and runtime capability checks. A worker is `ready` only after initialization and self-tests pass.
6. Connect the Kotlin application layer to MOLI's typed job, event, result and cancellation contracts.
7. Run host CMake/CTest and sanitizer checks, Android Gradle unit tests, native CMake builds and device tests. Preserve the last known passing ABI artifacts; do not run ABI builds automatically.
8. Remove obsolete nested copies only after destination hashes, references, builds and tests prove the migration complete.

## Non-goals and safety gates

- A source catalogue is not proof that an upstream project is built, linked, packaged or available at runtime.
- Do not import Linux/systemd/Python command execution into the Android app process.
- Do not advertise placeholder JNI stubs or unregistered worker codenames as available capabilities.
- Do not remove FFmpegKitNext until the standalone native FFmpeg runtime and all required media operations pass parity tests.
