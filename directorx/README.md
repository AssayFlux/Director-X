# Director X application architecture

This directory is the application-facing integration boundary for Gamma. Existing Android screens and feature implementations remain in `app/` during migration; they are not duplicated or moved until their dependencies and resource references have been mapped.

## Ownership

- `application/`: use cases, app-level state and lifecycle coordination.
- `integration/`: typed contracts between Android features and MOLI.
- `ui/`: future shared UI modules only where extracting from the existing app is safe.

The Android application remains the composition root. UI code must not call native worker implementations directly; it calls typed application services, which submit work to MOLI and observe job events/results.

Migration rule: preserve existing package names, navigation, resources, database schemas and saved-state behavior until parity tests prove a move is safe.
