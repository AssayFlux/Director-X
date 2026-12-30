# Engineering operations and contribution rules

## 1. Repository scope

- Repository: `AssayFlux/Director-X`
- Active engineering branch: `Alpha`
- Android application ID and namespace: `com.directorx.editor`
- Director X is one Android application. MOLI and MADAM are internal subsystems.

Do not change application identity, release signing identity, project persistence format or user data migrations without explicit owner approval and compatibility tests.

## 2. Source ownership

- `app/`: Android application, Compose UI, editor state, platform integration and JNI build.
- `engine/core/`: portable MOLI orchestration core.
- `engine/host/`: host-only process execution and adapters.
- `MADAM/`: memory telemetry, admission, diagnostics and forecasting.
- `Models/`: model catalogue and payload provenance.
- `Assets/`: shared source/brand assets.
- `third_party/`: upstream mirrors and pinned dependencies.
- `Licences/`, `Notices/`, `Acknowledgements/`: legal and attribution records.

## 3. Change workflow

Read current Alpha HEAD and relevant implementation/tests/workflows; identify callers, lifecycle owners, resource boundaries and persistence compatibility; make grouped focused changes; add regression tests; review the complete diff; run one consolidated CI verification after grouped changes; report exact commit and evidence with unresolved device, licensing, service or release dependencies.

Do not claim success without direct evidence or silently skip a failed check.

## 4. Kotlin and native engineering

Use lifecycle-owned coroutine scopes; keep UI state observable and mutations on the canonical project/editor path; avoid duplicate sources of truth; use bounded queues, explicit cancellation and deterministic resource admission; keep Android-safe APIs in Android adapters and POSIX-only behavior in host targets; release decoders, model sessions, native allocations, descriptors and temporary files on all terminal paths; preserve JNI contracts and ABI expectations with tests.

## 5. Documentation policy

This maintained documentation set is the first-party product/engineering reference. Update the relevant page when source behavior changes. Keep the Alpha Upgradation Plan as the roadmap. Do not delete, replace or paraphrase third-party licence texts, notices, acknowledgements, copyright headers or upstream documentation as part of first-party documentation maintenance.

## 6. Versioning

Update only root `version.properties` for Android version name/code. Check Play Console's highest uploaded version code before release. Keep localized Fastlane changelogs aligned and verify the built artifact's manifest. See [Build, test and release](BUILD_TEST_AND_RELEASE.md).
