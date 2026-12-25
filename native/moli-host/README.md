# MOLI host engine

This is Gamma's canonical host-side C++20 orchestration engine. It is deliberately separate from the Android-native build because its process runner and command-backed workers use POSIX process APIs and filesystem paths.

- Public host APIs: `include/moli/`
- Host implementations: `src/`
- Shared upstream dependencies: repository-root `third_party/`
- Host tests: repository-root `tests/moli/`
- Android-portable engine: `app/src/main/cpp/moli/`

Build and test from the repository root:

```sh
cmake -S native/moli-host -B build/moli -DCMAKE_BUILD_TYPE=Release -DMOLI_BUILD_TESTS=ON
cmake --build build/moli --parallel 2
ctest --test-dir build/moli --output-on-failure
```

The host engine is not an Android worker runtime. Android integrations must use in-process native APIs, bounded payloads, descriptor-based storage, cancellation and explicit capability checks.
