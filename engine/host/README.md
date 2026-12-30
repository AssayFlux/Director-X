# MOLI host runtime

This target adds POSIX process execution and command-backed worker adapters on top of the shared portable core. It is a host development/runtime target, not the Android worker runtime.

- Shared core: `engine/core/`
- Host APIs and implementations: `engine/host/include/`, `engine/host/src/`
- Shared dependencies: repository-root `third_party/`
- Host tests: repository-root `tests/engine/`

Typical host build:
```sh
cmake -S engine/host -B build/engine-host -DCMAKE_BUILD_TYPE=Release -DMOLI_BUILD_TESTS=ON
cmake --build build/engine-host --parallel 2
ctest --test-dir build/engine-host --output-on-failure
```

The host process runner must not be treated as proof of Android worker availability. Android integrations use Android-safe in-process/native adapters and explicit capability checks. See [system architecture](../../docs/SYSTEM_ARCHITECTURE.md).
