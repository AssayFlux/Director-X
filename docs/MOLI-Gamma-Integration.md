# MOLI integration into Director X Gamma

The filesystem migration is complete: the standalone root `moli/` directory has been removed. MOLI components now live in Gamma's existing application, native, documentation, workflow, asset, dependency, test, tool, deployment and licence locations.

The canonical relocation map and source-boundary decisions are maintained in [`docs/MOLI/REPOSITORY_INTEGRATION_MAP.md`](MOLI/REPOSITORY_INTEGRATION_MAP.md).

## Runtime status

Filesystem integration does not mean every MOLI upstream project is built or available in the Android app.

- Android compiles the portable orchestration and memory-management core under `app/src/main/cpp/moli`.
- POSIX process execution and command-backed workers are host-only under `native/moli-host`.
- Host tests and CMake package checks live under `tests/moli` and are run by MOLI Engine CI.
- The 25 upstream projects are catalogued under root `third_party`; each requires its own platform, ABI, licence and runtime validation.
- Android worker availability remains unavailable until a real in-process adapter is registered and passes initialization and device tests.
- FFmpegKitNext remains until the native media implementation has full operation parity and no Kotlin callers remain.

The next work is runtime integration: typed Kotlin job APIs, Android worker adapters, JNI lifecycle and cancellation, and device-level validation.
