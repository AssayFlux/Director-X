# MOLI to Gamma repository integration map

Gamma now has a consolidated filesystem with one shared MOLI core, a separate host runtime, and Android-specific integration.

## Canonical destinations

| Component | Gamma destination | Status |
|---|---|---|
| Shared engine contracts and memory manager | `native/moli-core/include/**`, `native/moli-core/src/**` | Single source of truth compiled by both host and Android targets. |
| Host C++ runtime and POSIX workers | `native/moli-host/**` | Host-only process runner, FFmpeg/ORBIT command adapters and CMake package. |
| Android JNI and platform adapters | `app/src/main/cpp/jni/**`, `app/src/main/cpp/core/**` | Android-specific integration; native ABI packaging remains manual. |
| Android CMake entry point | `app/src/main/cpp/CMakeLists.txt` | Compiles the shared core from `native/moli-core`; does not compile host workers. |
| Host tests | `tests/moli/**` | Compiled by `native/moli-host/CMakeLists.txt`. |
| Upstream projects | `third_party/**` | One root source catalogue for all 25 projects, including FFmpeg. Root `.gitmodules` owns the seven submodule paths. |
| Application assets | `Assets/Branding/**` and `Assets/Models/**` | Migrated from the old MOLI tree; model assets and inference contract are rooted here. |
| Documentation | `docs/engine/**` and `docs/models/**` | Gamma integration, Android boundary, deployment, workflow and worker documentation. |
| GitHub Actions | `.github/workflows/moli-*.yml` | Gamma-native host CI, security, Granite export and release workflows. |
| Dependabot | `.github/dependabot.yml` | Root configuration covers Actions and Python model tooling. |
| Licences and notices | `LICENSES/third_party/**` (upstream notices) | Project and upstream notices centralized. |
| Host tools | `tools/moli/**` | Upstream audit, model export, inference and telemetry utilities. |
| Host deployment | `deploy/moli/**` | Systemd worker hardening configuration; not part of the Android APK. |

## Source boundary

- `native/moli-core` is the single source of truth for engine and memory-management code. Do not copy it into the Android module or host module again.
- `native/moli-host` compiles the shared core and adds POSIX process execution and host command workers.
- Android CMake compiles the same shared core and adds only Android-safe JNI/platform adapters.
- The former root `moli/` project and the Android-local duplicate core tree have been removed.
- Root `third_party/` is the only upstream source location. The former nested `moli/third_party` and Android-local JSON copies have been removed.

## Verified integration boundaries

- The upstream catalogue contains 25 expected project directories; presence does not mean every project is compiled or runtime-ready.
- Root `.gitmodules` aligns with root `third_party`; nested submodule metadata is removed.
- The direct FFmpeg JNI library remains diagnostic-only for an ABI until all six required shared libraries and configured headers are present and validated.
- The FFmpegKit AAR/build/provenance integration has been removed from Gamma. Kotlin FFmpegKit call sites remain migration debt until replaced by the direct native API and MOLI worker contracts.
- Host process runners and command-backed workers are not Android-ready and must not be linked into the APK.

## Next integration sequence

1. Add Android memory telemetry and bounded job lifecycle ownership on top of the shared core.
2. Complete the existing direct-libav* JNI path by supplying pinned per-ABI libraries and configured headers, then connect its typed operations to descriptor-based SAF/MediaStore I/O.
3. Register the first in-process Android workers and connect Kotlin job submission, events, results and cancellation.
4. Add upstream projects individually with pinned revisions, licence notices, ABI/model checks and runtime tests.
5. Preserve the latest passing ABI artifacts; run native Android ABI builds only through the manual QA workflow.
6. Migrate all remaining Kotlin FFmpegKit call sites to direct libav* JNI operations and MOLI worker contracts; do not restore the obsolete wrapper integration.

## Safety boundaries

- Do not import Linux/systemd/Python command execution into the Android app process.
- Do not advertise placeholder JNI stubs or unregistered worker codenames as available capabilities.
- Granite's memory forecast is advisory only; deterministic live memory checks remain authoritative.
