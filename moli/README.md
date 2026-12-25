# MOLI host engine source

This directory now contains only the host-side C++20 orchestration engine and its CMake build.

The Gamma-integrated project layout is:

- Android-portable engine and memory manager: `app/src/main/cpp/moli/`
- Android JNI and media bridge: `app/src/main/cpp/jni/`
- Host public headers and host-only process/worker implementations: `moli/include/` and `moli/src/`
- Host tests: `tests/moli/`
- Upstream projects and nlohmann-json: root `third_party/`
- Model/export and upstream audit tools: `tools/moli/`
- MOLI application assets: `Assets/MOLI/`
- MOLI documentation: `docs/MOLI/`
- MOLI licence notices: `LICENSES/MOLI/`
- Host deployment configuration: `deploy/moli/`

The former nested copies of assets, documentation, tests, deployment files, licences, workflows and upstream dependencies have been consolidated into those Gamma locations. Root `.gitmodules` is authoritative.

## Host build

From the repository root:

```sh
cmake -S moli -B build/moli -DCMAKE_BUILD_TYPE=Release -DMOLI_BUILD_TESTS=ON
cmake --build build/moli --parallel
ctest --test-dir build/moli --output-on-failure
```

The host target intentionally includes POSIX process execution and command-backed workers. Those sources are not part of the Android target. Android compiles only the portable engine and memory manager from `app/src/main/cpp/moli`; Android worker adapters must use in-process native APIs and Android storage descriptors.
