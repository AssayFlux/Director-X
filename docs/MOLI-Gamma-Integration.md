# MOLI integration into Director X Gamma

This is a staged migration into Gamma's existing repository layout, not a second
standalone project. The original `moli/` tree remains intact until every file is
relocated, references are updated, and validation passes.

## Relocation map

| MOLI source | Gamma destination | Rule |
|---|---|---|
| `moli/Assets/**` | `Assets/MOLI/**` | Preserve binary assets and directory structure. Model weights remain model artifacts; do not package them in the APK by default. |
| `moli/docs/**` | `docs/MOLI/**` | Keep technical docs in the repository documentation tree. |
| `moli/.github/workflows/**` | `.github/workflows/**` | Transfer only after adapting branch filters, path filters, and working directories for the monorepo. |
| `moli/include/moli/**` | `app/src/main/cpp/moli/include/moli/**` | Integrate as the public native engine API. |
| `moli/src/**` | `app/src/main/cpp/moli/src/**` | Separate portable orchestration from POSIX process/host workers before Android compilation. |
| `moli/CMakeLists.txt` | Android CMake subdirectory/target | Do not import the Linux target wholesale into the Android APK. |
| `moli/tests/**` | native host tests and Android tests | Preserve engine unit tests; add Android JNI/instrumentation coverage. |
| `moli/third_party/**`, `moli/LICENSES/**`, `moli/.gitmodules` | root dependency/vendor and licence layout | Preserve pinned revisions, submodule metadata, notices, and per-platform build gates. |
| `moli/tools/**` | `tools/moli/**` | Update workflow and script paths together. |
| `moli/android/**` | Android app/native integration | Incorporate only Android-relevant material. |
| `moli/deploy/systemd/**` | host deployment documentation | Keep Linux service deployment out of Android assets. |

## Android build boundary

MOLI's current standalone CMake project includes POSIX process execution and command
workers. A successful Linux build is not proof of Android NDK compatibility. Gamma
must compile a portable orchestration/memory/contracts target separately from host
process execution. Android workers should use in-process native adapters/JNI or
explicitly supported Android services. Do not report a worker available until its
implementation is registered and tested.

## Completion gates

1. Relocate assets, docs, workflows, tools, upstream catalogue, and licence notices.
2. Integrate portable MOLI headers/sources into Gamma's Android CMake graph.
3. Isolate or replace host-only process execution for Android.
4. Connect Kotlin job submission, lifecycle events, cancellation, progress, and results.
5. Register real worker adapters and report truthful capability/availability.
6. Run MOLI host tests plus Android Gradle/CMake builds and supported ABI validation.
7. Remove the staging `moli/` directory only after all files and references are accounted for.
