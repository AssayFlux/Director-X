# Director X processing engine

The processing engine is an internal subsystem of the Director X Android application.

- `core/`: portable C++20 orchestration and memory-admission contracts shared by Android and host targets.
- `host/`: POSIX process execution and command-backed host adapters; not packaged as the Android worker runtime.
- Android integration: `../app/src/main/cpp/` provides JNI, NDK and Android-safe adapters.
- Upstream source: repository-root `../third_party/`.
- Host tests: repository-root `../tests/engine/`.

Keep platform-specific execution outside the portable core. A worker catalogue identity is not proof of a registered adapter, available dependency, model readiness or device acceptance. See [system architecture](../docs/SYSTEM_ARCHITECTURE.md).
