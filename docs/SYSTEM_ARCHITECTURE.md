# System architecture

## 1. System boundary

Director X is one Android application. MOLI and MADAM are internal subsystems, not separate applications. The application is primarily Kotlin/Android with a portable C++20 orchestration core and JNI/platform integration.

## 2. Main layers

| Layer | Location | Responsibility |
|---|---|---|
| Android UI and app lifecycle | `app/src/main/java/` | Compose screens, navigation, lifecycle, permissions and platform integration |
| Project/editor state | `app/src/main/java/` | Canonical project document, editor transactions, persistence, undo/redo and UI state |
| Media pipeline | `app/`, native integration and Android media APIs | Preview, media processing and export paths |
| MOLI portable core | `engine/core/` | C++20 job, plan, tool, event, worker and memory-admission contracts |
| Android native adapter | `app/src/main/cpp/` | JNI bridge, NDK build and Android-safe native adapters |
| Host runtime | `engine/host/` | POSIX process execution and host-only command adapters; not the Android worker runtime |
| MADAM | `MADAM/` | Memory telemetry, deterministic resource admission, pressure response, diagnostics and advisory forecasting |
| Upstream dependencies | `third_party/` | Pinned third-party source mirrors and dependency code |
| Models and assets | `Models/`, `Assets/`, app assets | Model catalogue, checksums, source assets and packaged payloads |

## 3. Ownership rules

- The Android application owns user-facing workflows and project lifecycle.
- The canonical project/editor model owns the authoritative editable timeline and composition state.
- MOLI owns orchestration contracts and dispatch lifecycle; it does not become a second project database.
- MADAM owns memory telemetry and deterministic admission policy. Predictive models are advisory and cannot approve unsafe allocations or override hard limits.
- Host-only POSIX process runners stay outside Android packaging.
- Individual model and worker names remain distinct. SABNAM is the user-facing AI editing umbrella, not a replacement name for Granite, Whisper, MOLI, MADAM or other components.

## 4. Media and project flow

Media is imported through Android-supported access mechanisms, represented in the project by stable source references/identities and arranged through editor transactions. The preview path composes project state for playback. Export uses an explicit export workflow and validates the output artifact. Interchange adapters translate supported project semantics and must report lossy or unsupported fields.

The preview and export paths must share timeline semantics where possible. A preview sample is not proof of full-length decode, audio/video synchronization, codec support or successful export.

## 5. SABNAM integration

SABNAM follows a constrained pipeline:

1. Capture the user brief and output constraints.
2. Inspect only selected, authorized project media.
3. Produce bounded evidence through available analysis workers.
4. Generate a structured plan using the configured local planner when its payload/runtime gates pass.
5. Validate and compile operations against the current project revision.
6. Apply through the canonical editor transaction.
7. Prepare a revision-bound preview and request user approval for the next action.
8. Accept revisions or manual takeover without losing project history.

Model output must never become arbitrary shell, filesystem or raw native commands.

## 6. Resource and concurrency model

- Admit expensive work through deterministic resource policies.
- Bound input sizes, memory, CPU, concurrency, temporary storage and output.
- Make cancellation observable and propagate it to underlying work.
- Reject stale results using project/source revision identity.
- Release decoders, model sessions, file descriptors and temporary files on every completion/failure/cancellation path.
- If forecasts or telemetry are unavailable, fall back to conservative deterministic budgets.

## 7. Architecture verification

Use Android unit tests, native tests, repository contracts, build/lint checks, host consumer tests and device instrumentation. Runtime, performance, codec and hardware claims require tests on the stated device/OS/asset matrix. See [build and release](BUILD_TEST_AND_RELEASE.md).
