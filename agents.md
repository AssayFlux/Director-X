# Director X — Alpha Agent and Contributor Rules

## Repository and branch scope

- Repository: `AssayFlux/Director-X`.
- Active engineering branch for this project: `Alpha`.
- Make requested repository changes directly on `Alpha`. Do not create branches or pull requests unless the owner explicitly changes this instruction.
- Do not modify other branches as part of Alpha work.
- Director X is one Android application. MOLI is its internal orchestration/worker subsystem; MADAM owns memory telemetry, admission, allocation policy and pressure response.
- Android application ID and namespace remain `com.directorx.editor`; changing them requires explicit owner approval.

## Architecture boundaries

- Android app, Compose UI, navigation and platform services: `app/`.
- Portable MOLI engine: `engine/core/`.
- Android JNI and platform adapters: `app/src/main/cpp/`.
- MADAM native governor, Android policies, models and tooling: `MADAM/`.
- Upstream source mirrors: `third_party/`; preserve their pinned revisions and per-project licensing.
- Model intake/catalogue is not proof of runtime integration. A model is active only when its exact weights, sidecars, provenance, licensing, checksum, adapter, resource policy, readiness state and supported-device behavior are established.
- Keep host-only POSIX executables, Python adapters and deployment tools out of Android runtime packaging.

## Preservation and safety

- Preserve Alpha UI/UX, app identity, signing records, user-project/database compatibility, migrations and important legal/privacy/release records unless the owner explicitly requests a change.
- Preserve model cards, upstream licences, copyright notices, attribution and provenance. Do not infer redistribution rights from repository presence.
- Never commit private keys, keystores, passwords, API secrets or local machine paths.
- Do not allow model output to invoke arbitrary shell commands or raw FFmpeg arguments. AI output must pass typed allowlisted contracts and canonical project transactions.
- Keep preview and export semantics aligned; never report a sampled preview check as proof of full playback or A/V synchronization.

## Engineering workflow

1. Read the current `Alpha` head and relevant source files before editing.
2. Inspect callers, tests, workflows, model manifests and documentation before changing interfaces.
3. Make focused, end-to-end changes on Alpha; do not create a branch or PR.
4. During the engineering-first stage, do not manually run builds, tests, emulator/device checks or QA unless the owner authorizes the verification stage.
5. Inspect the exact changed files and current Alpha head after writes.
6. State precisely what changed and what remains blocked by model payloads, licensing, external credentials or physical-device acceptance.
7. Never claim a build, test, device run, release or worker acceptance succeeded without direct evidence.
