# Director X processing engine

The processing engine is an internal subsystem of the Director X application, not a separate application or repository product.

- `core/` — portable C++ orchestration contracts, job execution and memory admission shared by Android and host targets.
- `host/` — Linux/POSIX process runtime and command-backed worker adapters. This target is not linked into the Android APK.
- Android integration — `../app/src/main/cpp/` provides JNI, NDK and Android platform adapters around the shared core.
- Upstream source dependencies — repository-root `../third_party/`.
- Host acceptance tests — repository-root `../tests/engine/`.

Android and host builds compile the same core sources. Keep platform-specific process execution and worker registration outside the portable core. Worker availability must reflect concrete adapters, dependencies, initialization and acceptance checks—not catalogue entries alone.
