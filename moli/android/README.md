# MOLI Android integration boundary

The Android product consumes MOLI's portable orchestration core, not its Linux deployment environment.

## Portable core
The Android target may compile the engine and memory manager plus explicitly enabled in-process adapters. The Linux-oriented process runner, command-backed worker bootstrap, systemd deployment files and Python model adapters must remain outside the Android APK by default.

The full upstream implementations remain preserved under `moli/` for host builds and selective porting.

## Required Android host services
1. Memory telemetry backed by Android process/runtime APIs and native process metrics.
2. A bounded job executor with explicit shutdown and cancellation.
3. SAF/MediaStore descriptor access; no arbitrary user-provided path execution.
4. A JNI registry lifetime that outlives active jobs and cannot mutate during execution.
5. Typed request/result/event conversion with bounded UTF-8 payloads.
6. Worker capability reporting derived from actual registration and runtime checks.

## Worker state vocabulary
- `not_integrated`: no Android adapter exists.
- `runtime_missing`: adapter exists but a required native library/model is absent.
- `ready`: adapter, ABI assets, initialization and required self-tests passed.
- `busy`: ready worker currently has no capacity.
- `failed`: initialization or health check failed.

Only `ready` is advertised as available. The catalogue is descriptive metadata, not proof of integration.
