# Model and asset license review index

Model weights and sidecars have terms independent of the software implementation and runtime libraries. This directory contains the model-specific rights reviews currently recorded in Alpha.

- `GraniteTTM/MODEL-LICENSE-REVIEW.md` — review required; do not bundle or redistribute the Granite TTM-R2 checkpoint until the exact model card, artifact and applicable terms are approved.

The current Android bundle is enumerated in [model asset packaging](../../docs/model-assets-integration.md). Every bundled or downloadable model must have its own pinned source/revision, artifact hash, model card, exact weight/sidecar license, commercial-use and redistribution assessment, attribution, and release packaging decision.

A checksum proves byte identity, not legal permission. Missing review records are unresolved release gates, not implied approval.
