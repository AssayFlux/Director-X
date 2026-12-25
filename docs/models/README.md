# Director X model assets

This directory contains optional machine-learning model checkpoints and runtime artifacts used by Director X capabilities. Files are grouped by model or capability, not by the former source project.

- `../MAAM/models/GraniteTTM/` — pinned IBM Granite Time-Series TTM-R2 checkpoint and its model-specific inference documentation.
- `docs/models.md` — model inventory, integration status, runtime requirements and licensing review notes.
- `MAAM/prediction/` — development-time export, validation and inference utilities.

A source checkpoint is not a deployable runtime by itself. Use only validated artifacts with matching manifests and checksums. Preserve upstream model cards, license terms and provenance. Do not enable optional models until target-device validation and resource-safety checks pass.
