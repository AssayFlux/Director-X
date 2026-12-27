# Director X repository automation

The active integration branch for this project is `Alpha`. Director X is the product and release unit; MOLI and MADAM are internal subsystems.

## Current Alpha workflows

| Workflow | Trigger / scope | Purpose |
|---|---|---|
| `.github/workflows/code-quality.yml` | Push/PR to Alpha and manual dispatch | Repository contracts, Python/MADAM checks, Android unit/compile/lint gates and Android instrumentation. |
| `.github/workflows/qa-apk.yml` | QA workflow triggers defined in the workflow | Builds and publishes the QA APK artifact. |
| `.github/workflows/release-aab.yml` | Release workflow triggers defined in the workflow | Builds the Android App Bundle for release packaging. |

The Code Quality workflow checks out Git LFS objects because model payloads are tracked with LFS. The Gradle model-copy task also rejects unresolved LFS pointer signatures so a small text pointer cannot pass a non-empty-file check and be packaged as a model.

## Engineering and verification discipline

- The current engineering-first stage is source changes only. Do not manually launch builds, tests, emulator/device runs or QA until the owner authorizes verification.
- Workflow triggers are repository configuration. A push to Alpha can automatically activate the configured Code Quality workflow; do not claim that no CI ran unless the workflow state was actually checked.
- Host C++/POSIX adapters must remain outside Android runtime packaging.
- A successful repository contract or compile job does not prove physical-device playback, model performance, thermal behavior, preview/export parity or release readiness.
- Do not report a workflow as passed without inspecting the exact run and commit SHA.
