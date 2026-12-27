# Director X model documentation

This directory contains model policy and integration documentation for Director X.

- [Model registry index](../models.md)
- [Repository model catalogue](../../Models/README.md)
- [MADAM — Memory Allocation, Diagnostics, Automation & Adaptive Management](../../MADAM/README.md)
- [Granite TTM-R2 advisory forecaster](../../MADAM/models/GraniteTTM/README.md)

Application model artifacts belong under the repository-level `Models/<Capability>/<ModelName>/` catalogue. They are source-controlled, version-pinned artifacts and are not Android APK assets. Runtime engines download accepted artifacts into feature-owned app-private storage and verify SHA-256 before inference.

Memory-prediction assets and their inference contracts belong under `MADAM/models/`; Granite TTM-R2 remains at `MADAM/models/GraniteTTM/`. Granite model export, inference, telemetry sampling and contract tests are consolidated under `MADAM/tools/`.

Preserve model cards, upstream provenance, exact checksums and weight-specific licence review. A source checkpoint or catalogue entry is not a deployable runtime. Do not enable optional models until their runtime contract, legal review and target-device safety gates pass.
