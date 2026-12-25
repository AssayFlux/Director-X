# MOLI automation in Gamma

MOLI automation is integrated into Gamma's repository-level GitHub Actions and Dependabot configuration. Workflows use the Gamma branch and Gamma-native paths; the original standalone workflow files under the nested MOLI project are no longer authoritative.

| Workflow | Trigger | Purpose |
|---|---|---|
| `.github/workflows/moli-engine-ci.yml` | Gamma push/PR on MOLI, native, tests, tools and upstream paths; weekly; manual | Granite contract tests, C++20 host build, CTest, installed-package consumer, ASan/UBSan and read-only audit of all 25 upstream directories. |
| `.github/workflows/moli-security.yml` | Gamma push/PR, weekly; manual | CodeQL C++ analysis with least-privilege permissions. |
| `.github/workflows/moli-granite-ttm-onnx-export.yml` | Model-tool/checkpoint changes; manual | Export and validate the pinned Granite TTM-R2 ONNX model, then upload model, manifest and checksums as an artifact. Uses Python 3.12 for the pinned NumPy dependency. |
| `.github/dependabot.yml` | Weekly | Updates GitHub Actions and the Python model-tool dependencies in `tools/moli/models`. |

## Build and release boundaries

- Host MOLI CMake tests compile from `tests/moli`; upstream dependencies are sourced from root `third_party`.
- Android app validation remains in Gamma's existing Android Validation workflow and uses the portable MOLI source under `app/src/main/cpp/moli`.
- Granite export is intentionally not part of every pull-request build because it installs a large ML toolchain and may download model artifacts.
- The host systemd hardening file is documentation/configuration only; no deployment workflow or deployment host is configured.
- A successful host build does not prove Android worker readiness, device compatibility, or release qualification.
- FFmpegKitNext removal remains gated on native media-operation parity and complete Kotlin caller migration.
