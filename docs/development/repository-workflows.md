# Director X repository automation

Director X automation is maintained in the repository's shared GitHub Actions and Dependabot configuration. Engine, model and upstream-source checks are part of the Director X application repository; the internal orchestration engine is not published as a separate MOLI product.

| Workflow | Trigger | Purpose |
|---|---|---|
| `.github/workflows/directorx-engine-ci.yml` | Gamma push/PR for engine, tests, tools and upstream changes; weekly; manual | Engine contract tests, host C++20 build, CTest, installed-package consumer, ASan/UBSan and read-only audit of the upstream source catalogue. |
| `.github/workflows/directorx-engine-security.yml` | Gamma push/PR and scheduled/manual runs | CodeQL C++ security analysis with least-privilege permissions. |
| `.github/workflows/directorx-model-export.yml` | Model-tool/checkpoint changes; manual | Export and validate the pinned Granite TTM-R2 ONNX model, then upload the model, manifest and checksums. |
| `.github/dependabot.yml` | Weekly | Updates GitHub Actions and Python model-tool dependencies in `tools/engine/models`. |

## Build and release boundaries

- Host engine tests compile from `tests/engine`; the host target is `engine/host`; upstream dependencies are sourced from root `third_party`.
- Android app validation compiles the portable engine from `engine/core` through `app/src/main/cpp/CMakeLists.txt`.
- Granite export is separate from ordinary pull-request validation because it installs a large ML toolchain and may download model artifacts.
- The host systemd hardening file is configuration only; no deployment host or deployment workflow is configured.
- A successful host build does not prove Android worker readiness, device compatibility, or release qualification.
- The old standalone MOLI release workflow has been removed. Director X is the product and release unit; the orchestration engine is an internal subsystem.
- FFmpegKit artifacts and promotion tooling have been removed. Remaining Kotlin media call sites still require migration to the direct JNI API and engine job lifecycle.
