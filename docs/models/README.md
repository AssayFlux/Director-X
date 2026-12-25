# Director X model documentation

This directory contains model policy and integration documentation for Director X.

- [Model registry index](../models.md)
- [MAAM — Memory Allocation, Assessment & Management](../../MAAM/README.md)
- [Granite TTM-R2 advisory forecaster](../../MAAM/models/GraniteTTM/README.md)

Memory prediction assets belong under `MAAM/models/`, not in a separate MOLI-branded asset or documentation tree. Other application model assets belong under the shared `Assets/Models/` taxonomy. Model tooling remains at its current source location until build, workflow, test and documentation references are migrated together.

A source checkpoint is not a deployable runtime. Preserve model cards, provenance, exact checksums and weight-specific licence review. Do not enable optional models until their runtime contract and target-device safety gates pass.
