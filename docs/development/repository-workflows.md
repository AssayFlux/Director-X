# Director X engine automation in Gamma

Engine automation is integrated into Gamma's repository-level GitHub Actions and Dependabot configuration. All workflows use Gamma-native paths; the standalone workflows under the old MOLI mirror are no longer authoritative.

| Workflow | Trigger | Purpose |
|---|---|---|
| `.github/workflows/moli-engine-ci.yml` | Gamma push/PR on host, Android-native, tests, tools and upstream paths; weekly; manual | Granite contract tests, host C++20 build from `engine/host`, CTest, installed-package consumer, ASan/UBSan and read-only audit of all 25 upstream directories. |
| `.github/workflows/moli-security.yml` | Gamma push/PR, weekly; manual | CodeQL C++ analysis with least-privilege permissions. |
| `.github/workflows/moli-granite-ttm-onnx-export.yml` | Model-tool/checkpoint changes; manual | Export and validate the pinned Granite TTM-R2 ONNX model, then upload model, manifest and checksums. Uses Python 3.12 for the pinned NumPy dependency. |
| `.github/workflows/moli-release.yml` | Tags matching `moli-v*`; manual | Build and test the Linux x86_64 host package, upload an artifact, and publish a GitHub Release only for MOLI version tags. The write permission is isolated to the publish job. |
| `.github/dependabot.yml` | Weekly | Updates GitHub Actions and Python model-tool dependencies in `tools/engine/models`. |

## Build and release boundaries

- Host MOLI tests compile from `tests/engine`; the host target is `engine/host`; upstream dependencies are sourced from root `third_party`.
- Android app validation compiles the portable MOLI source from `engine/core` through `app/src/main/cpp/CMakeLists.txt`.
- Granite export is intentionally separate from ordinary pull-request validation because it installs a large ML toolchain and may download model artifacts.
- The host systemd hardening file is configuration only; no deployment host or deployment workflow is configured.
- A successful host build does not prove Android worker readiness, device compatibility, or release qualification.
- FFmpegKit artifacts and promotion tooling have been removed; remaining Kotlin call sites still need migration to the direct JNI API and MOLI worker lifecycle.
