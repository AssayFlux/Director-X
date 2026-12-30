# Android native integration

This directory contains Director X's Android NDK/JNI integration around the portable MOLI core. Exact native worker registrations and readiness states are defined by source and tests; do not infer runtime capability from a catalogue name alone.

## Responsibilities
- Build and link Android-safe C/C++ components for configured ABIs.
- Expose bounded JNI contracts to Kotlin.
- Bridge native job lifecycle, progress, cancellation and results.
- Enforce typed input validation and resource limits.
- Keep host-only POSIX process execution outside the Android package.

## Worker and model boundaries

A worker can be catalogued, registered, attached to an Android dispatcher, backed by a model/runtime, tested and device-accepted as separate states. Specialist inference is available only when exact payload, sidecars, runtime and device gates pass. SAGE deterministic planning is not Granite language-model inference. Granite TTM-R2 forecasting is not the Granite 3.3 2B editing planner.

## Media safety

Do not restore arbitrary shell/FFmpeg command execution. Use typed native operations, bounded SAF staging, private temporary storage, cancellation, artifact validation and atomic publication. Preview/export behavior must remain aligned with canonical project semantics.

See [system architecture](../../../../docs/SYSTEM_ARCHITECTURE.md), [SABNAM](../../../../docs/SABNAM_AI_EDITING.md) and [build/test/release](../../../../docs/BUILD_TEST_AND_RELEASE.md).
