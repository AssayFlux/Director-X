# Native runtime ownership

The Android NDK implementation lives in `app/src/main/cpp`.

- Android-portable MOLI engine and public headers: `app/src/main/cpp/moli/include` and `app/src/main/cpp/moli/src`.
- Linux host-only process runner and command-backed workers: `native/moli-host`.
- MOLI host tests: `tests/moli`.
- MOLI upstream sources: repository-level `third_party`; source presence is not Android ABI readiness.
- MOLI tooling and host deployment material: `tools/moli` and `deploy/moli`.
- Android JNI bridges and native media implementation: `app/src/main/cpp/jni`.
- Native media safety primitives: `app/src/main/cpp/core`.

Do not compile POSIX process execution or command-backed host adapters into the Android APK. Android worker availability must be derived from actual in-process registration, ABI assets, initialization and self-tests.
