# Director X ↔ MOLI integration contracts

This layer will own stable Kotlin-facing request, progress, cancellation and result contracts.

Required contract properties:
- stable job ID and worker codename;
- typed/validated input payloads and result payloads;
- progress and terminal events with explicit states;
- cancellation and resource-admission outcomes;
- capability discovery based on registered native workers, never the static worker catalogue;
- Android content URI / file-descriptor access without exposing arbitrary filesystem paths.

No feature should claim a worker is available until its native adapter is registered and its ABI/device acceptance tests pass.
