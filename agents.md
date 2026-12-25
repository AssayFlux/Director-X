# Director X — Gamma Agent and Contributor Rules

## Project and branch scope

- Repository: `AssayFlux/Director-X`.
- This task workspace is the `Gamma` integration/testing branch.
- Alpha, Beta and MOLI are separate working source branches. Never write to, merge into, reset, or otherwise modify them while working on Gamma.
- Gamma combines Alpha's Android application/UI/UX with the AssayFlux MOLI orchestration engine as an internal subsystem. There is one Director X product identity and one application asset/documentation structure; MOLI is not a second application or parallel project tree.
- Android application ID and namespace remain `com.directorx.editor`; changing them requires explicit owner approval.

## Architecture boundaries

- Shared portable MOLI engine and memory manager: `engine/core/`.
- Host-only POSIX process runtime and command adapters: `engine/host/`. Never link host process execution into Android.
- Android JNI and platform adapters: `app/src/main/cpp/jni/` and `app/src/main/cpp/core/`.
- Android CMake must compile the shared `engine/core`; it must not duplicate the core under the app module.
- Upstream source mirrors have one canonical root at `third_party/`; model and app assets live under `Assets/Branding/ and Assets/Models/`; upstream notices remain under `LICENSES/third_party/`.
- Upstream catalogue entries are not evidence of Android compilation or worker availability. Report a worker as ready only after its Android adapter, dependencies, initialization, health checks and acceptance tests pass.

## Preservation rules

- Preserve Alpha's user-facing UI/UX, navigation, branding, app identity, certificates, signing identity records and important documents unless the owner explicitly names a change.
- Preserve user-project/database/archive compatibility and existing migrations.
- Preserve third-party source trees, nested notices, upstream licences, model cards and attribution. Do not flatten or replace distinct upstream licences with the root project licence.
- Never commit private keys, keystores, passwords, API secrets or local machine paths.
- Keep privacy, legal, licensing and release status accurate; do not fabricate legal owners, jurisdictions, approvals or distribution rights.

## Native and ABI policy

- Gamma's target media architecture is direct upstream FFmpeg through libav* JNI and MOLI worker registration, not FFmpegKit.
- Keep the upstream FFmpeg source and applicable LGPL/GPL texts. Do not enable GPL/nonfree components without a separate reviewed decision.
- Do not claim the Android FFmpeg runtime is available while CMake selects its diagnostic-only stub.
- Do not run ABI builds automatically or repeatedly. Preserve the latest verified passing ABI artifacts; ABI builds are manual and require explicit task scope.
- Host-only worker executables, Python model adapters and systemd deployment files must remain outside the Android APK.

## Change discipline

1. Read the current Gamma branch head and relevant files before editing.
2. Audit references, callers, tests, workflows and documentation before deleting or moving a path.
3. Make focused changes on Gamma only; do not opportunistically remove Alpha app screens or required records.
4. Inspect the full changed-path list and verify that no other branch was modified.
5. Run only relevant checks that do not violate the manual ABI policy. State clearly when checks were not run.
6. Never claim a build, test, device run, release or worker acceptance succeeded without tool evidence.
