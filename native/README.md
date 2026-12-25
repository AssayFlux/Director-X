# Native architecture

- Shared, Android-portable MOLI engine contracts and implementation: `native/moli-core`.
- Android CMake/JNI integration: `app/src/main/cpp`.
- Android media JNI implementation and FFmpeg RAII helpers: `app/src/main/cpp/jni` and `app/src/main/cpp/core`.
- Linux host-only process runner and command-backed workers: `native/moli-host`.
- MOLI host tests: `tests/moli`.
- MOLI upstream sources: repository-level `third_party/`; source presence is not Android ABI readiness.
- MOLI tooling and host deployment material: `tools/moli` and `deploy/moli`.

The Android target must compile the shared MOLI core and Android-safe in-process adapters only. Do not compile POSIX process execution or command-backed host adapters into the APK. Worker availability must be derived from actual in-process registration, ABI/model assets, initialization and self-tests.
