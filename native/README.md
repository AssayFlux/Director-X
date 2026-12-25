# Native runtime ownership

The Android NDK implementation currently lives in `app/src/main/cpp` and is the source of truth. This directory defines ownership, not a duplicate native tree.

- MOLI orchestration source and public headers: `moli/src` and `moli/include`.
- Android JNI bridges and native media implementation: `app/src/main/cpp/jni`.
- Native media safety primitives: `app/src/main/cpp/core`.
- ABI-specific FFmpeg runtime artifacts and configured headers: expected under documented app native locations; not yet present in Gamma.

Keep Linux process execution and command-backed MOLI adapters out of the Android target. Enable a backend only after its Android implementation, ABI assets, license review and acceptance tests exist.
