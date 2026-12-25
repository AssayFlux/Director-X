# Director X host engine

This is Gamma's host-side C++20 orchestration target. It adds POSIX process execution and command-backed workers on top of the shared portable core.

- Shared engine and memory manager: `engine/core/`
- Host-only public APIs: `engine/host/include/moli/{media,process,workers}/`
- Host implementations: `engine/host/src/`
- Shared upstream dependencies: repository-root `third_party/`
- Host tests: repository-root `tests/engine/`
- Android target: the app CMake project compiles the same `engine/core` sources and adds only Android-safe adapters.

Build and test from the repository root:

```sh
cmake -S engine/host -B build/engine-host -DCMAKE_BUILD_TYPE=Release -DMOLI_BUILD_TESTS=ON
cmake --build build/engine-host --parallel 2
ctest --test-dir build/engine-host --output-on-failure
```

The host process runner and command-backed workers are not an Android worker runtime. Android integrations must use in-process native APIs, bounded payloads, descriptor-based storage, cancellation and explicit capability checks.
