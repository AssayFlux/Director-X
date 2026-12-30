# Director X — contributor and agent rules

## Repository
- Repository: `AssayFlux/Director-X`.
- Active engineering branch: `Alpha`.
- Make requested changes directly on Alpha unless the owner explicitly requests another workflow.
- Director X is one Android application. MOLI is the orchestration subsystem; MADAM owns memory telemetry, deterministic admission and pressure response.

## Architecture
- Android application/platform integration: `app/`.
- Portable C++20 orchestration: `engine/core/`.
- Host-only POSIX runtime: `engine/host/`.
- Android JNI/native adapter: `app/src/main/cpp/`.
- MADAM: `MADAM/`.
- Pinned upstream source: `third_party/`.

## Preservation
- Preserve app identity, signing records, user-project/database compatibility and migrations.
- Preserve third-party licence texts, copyright notices, acknowledgements, attribution, provenance and submodule pins.
- Never infer redistribution rights from a checksum, repository presence or runtime licence.
- Never commit private keys, keystores, passwords, API secrets or local machine paths.
- Model output must not invoke arbitrary shell commands, raw FFmpeg arguments, native symbols or unrestricted paths.
- AI changes must use typed operations and revision-checked canonical project transactions.
- Export requires explicit user approval.

## Workflow
1. Inspect current Alpha HEAD, source, tests, workflows and relevant documentation.
2. Make focused, end-to-end changes with regression coverage.
3. Keep Android and host platform boundaries intact.
4. Group related changes and avoid triggering CI for every small edit.
5. Review the diff and current branch head after writes.
6. Report exact commit, test/CI status and unresolved limitations.
7. Never claim a build, test, device run, release or legal review passed without direct evidence.

A cancelled workflow is not green. A skipped instrumentation job is not device acceptance. Source presence is not runtime readiness. A model hash is not redistribution permission. See `docs/README.md`.
