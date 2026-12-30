# MOLI portable orchestration core

This directory contains the shared C++20 orchestration and memory-admission implementation.

- `include/moli/engine/`: job, plan, tool registry, event and worker contracts.
- `include/moli/memory/`: memory telemetry, admission and queue contracts.
- `src/`: shared engine and memory-governance implementation.

Android and host targets compile the shared core with their respective platform adapters. Keep POSIX process execution and command-backed workers in `engine/host/`; keep Android-specific services in `app/src/main/cpp/`.

MOLI orchestrates approved work; the canonical Android project/editor model remains the source of truth for user edits. See [system architecture](../../docs/SYSTEM_ARCHITECTURE.md).
