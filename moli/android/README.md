# MOLI Android runtime

The Android build links the real MOLI orchestration engine and memory admission implementation from `moli/src`. Android-specific composition belongs here conceptually; JNI is currently under `app/src/main/cpp/jni` to match the Android Gradle externalNativeBuild layout.

The Android target intentionally excludes `process_runner.cpp`, command-backed workers and POSIX subprocess execution. Android workers must use in-process native libraries and Android platform APIs. The JNI bridge owns a process-lifetime ToolRegistry and Engine, and reports availability only from concrete registered Tool descriptors.

Next integration gates:
1. add a typed JNI job submission/cancellation/event API;
2. implement in-process LENS/WAVE/FORGE adapters on the direct FFmpeg C API;
3. add Android SAF descriptor-based input/output contracts;
4. register additional workers individually with pinned upstream sources/assets and tests.
