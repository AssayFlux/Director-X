# MOLI automation in Gamma

MOLI automation is integrated into Gamma's repository-level GitHub Actions and Dependabot configuration. All workflows use Gamma-native paths; the standalone workflows under the old MOLI mirror are no longer authoritative.

| Workflow | Trigger | Purpose |
|---|---|---|
| `.github/workflows/moli-engine-ci.yml` | Gamma push/PR on host, Android-native, tests, tools and upstream paths; weekly; manual | Granite contract tests, host C++20 build from `native/moli-host`, CTest, installed-package consumer, ASan/UBSan and read-only audit of all 25 upstream directories. |
| `.github/workflows/moli-security.yml` | Gamma push/PR, weekly; manual | CodeQL C++ analysis with least-privilege permissions. |
| `.github/workflows/moli-granite-ttm-onnx-export.yml` | Model-tool/checkpoint changes; manual | Export and validate the pinned Granite TTM-R2 ONNX model, then upload model, manifest and checksums. Uses Python 3.12 for the pinned NumPy dependency. |
| `.github/workflows/moli-release.yml` | Tags matching `moli-v*`; manual | Build and test the Linux x86_64 host package, upload an artifact, and publish a GitHub Release only for MOLI version tags. The write permission is isolated to the publish job. |
| `.github/dependabot.yml` | Weekly | Updates GitHub Actions and Python model-tool dependencies in `tools/moli/models`. |

## Build and release boundaries

- Host MOLI tests compile from `tests/moli`; the host target is `native/moli-host`; upstream dependencies are sourced from root `third_party`.
- Android app validation uses the portable MOLI source under `app/src/main/cpp/moli`.
- Granite export is intentionally separate from ordinary pull-request validation because it installs a large ML toolchain and may download model artifacts.
- The host systemd hardening file is configuration only; no deployment host or deployment workflow is configured.
- A successful host build does not prove Android worker readiness, device compatibility, or release qualification.
- FFmpegKitNext removal remains gated on native media-operation parity and complete Kotlin caller migration.
