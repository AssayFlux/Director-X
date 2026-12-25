# Director X application integration

Gamma keeps the existing Android app and Alpha-derived UI as the product shell. This directory defines the application integration boundary without relocating stable UI paths prematurely.

## Ownership

- `app/`: Android packaging, UI, navigation, lifecycle, permissions and SAF/MediaStore.
- `directorx/contracts/`: typed job, worker capability, event and result contracts.
- `directorx/application/`: use cases coordinating UI state with MOLI jobs.
- `moli/`: upstream MOLI engine, workers, source mirrors, models and licences.
- `app/src/main/cpp/`: Android JNI and ABI-specific native adapters.

## Invariants

1. UI code does not call native FFmpeg functions directly.
2. MOLI owns job planning, validation, dispatch, retries, cancellation and structured results.
3. Android I/O uses platform URIs/descriptors, not arbitrary shell paths.
4. Workers are available only after implementation, runtime assets, ABI packaging and acceptance tests pass.
5. Upstream source presence does not imply runtime availability.
6. FFmpegKit remains until every caller has a typed native replacement and parity tests pass.

See `architecture/INTEGRATION_MAP.md` and `../moli/android/README.md`.
