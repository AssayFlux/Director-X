# MOLI migration mirror

This directory is retained temporarily as a migration source mirror. Do not add new code, tests, assets, tools, workflows, licences or upstream dependencies here.

The canonical Gamma destinations are:

- Host C++20 engine and POSIX workers: `native/moli-host/`
- Android-portable engine and memory manager: `app/src/main/cpp/moli/`
- Host tests: `tests/moli/`
- Upstream projects: root `third_party/`
- Model/export and audit tools: `tools/moli/`
- Application assets: `Assets/MOLI/`
- Documentation: `docs/MOLI/`
- Licences: `LICENSES/MOLI/`
- Deployment configuration: `deploy/moli/`
- GitHub Actions and Dependabot: root `.github/`

The mirror will be removed after the host CMake/CTest/sanitizer workflow validates `native/moli-host` and a repository-wide reference audit confirms that no build, test, workflow, submodule or documentation path depends on this directory.
