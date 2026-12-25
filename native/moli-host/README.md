# MOLI host engine

This is Gamma's host-side C++20 orchestration target. It adds POSIX process execution and command-backed workers on top of the shared portable core.

- Shared engine and memory manager: `native/moli-core/`
- Host-only public APIs: `native/moli-host/include/moli/{media,process,workers}/`
- Host implementations: `native/moli-host/src/`
- Shared upstream dependencies: repository-root `third_party/`
- Host tests: repository-root `tests/moli/`
- Android target: the app CMake project compiles the same `native/moli-core` sources and adds only Android-safe adapters.

Build and test from the repository root:

```sh
cmake -S native/moli-host -B build/moli-host -DCMAKE_BUILD_TYPE=Release -DMOLI_BUILD_TESTS=ON
cmake --build build/moli-host --parallel 2
ctest --test-dir build/moli-host --output-on-failure
```

The host process runner and command-backed workers are not an Android worker runtime. Android integrations must use in-process native APIs, bounded payloads, descriptor-based storage, cancellation and explicit capability checks.
