# Director X documentation

This directory contains the maintained first-party documentation set for Director X Alpha.

## Start here

- [Product, features and workflows](USER_FEATURES_AND_WORKFLOWS.md)
- [System architecture](SYSTEM_ARCHITECTURE.md)
- [SABNAM AI editing](SABNAM_AI_EDITING.md)
- [Models, media assets and packaging](MEDIA_MODELS_AND_ASSETS.md)
- [Artifact-level model rights register](MODEL_ASSET_RIGHTS_REGISTER.md)
- [Model payload provenance and intake records](../Models/MODEL_PROVENANCE_AND_INTAKE.md)
- [Licensing, attribution and notices](LICENSING_ATTRIBUTION_AND_NOTICES.md)
- [Security, privacy and data handling](SECURITY_PRIVACY_AND_DATA.md)
- [Privacy policy draft](privacy-policy.md)
- [Play Data Safety worksheet](PLAY_DATA_SAFETY_WORKSHEET.md)
- [Billing and backend](BILLING_AND_BACKEND.md)
- [Build, tests, CI and release](BUILD_TEST_AND_RELEASE.md)
- [Engineering operations](ENGINEERING_OPERATIONS.md)

## Retained roadmap

- [Alpha Upgradation Plan](ALPHA_UPGRADATION_PLAN.md) — retained at the owner's request. It is a planning artifact, not a current status certificate; use the current branch and workflow evidence for live status.

## Authoritative repository records

- `version.properties` — Android version name and code.
- `docs/RELEASE_LEGAL_APPROVAL.json` — machine-readable, fail-closed production release approval record. Its current status is blocked; do not change it without the required evidence and authorized approvals.
- `Licences/`, `Notices/`, `Acknowledgements/` — retained third-party and project rights texts, notices and attribution records.
- `Models/` — model catalogue, payload manifests, source references and checksum records.
- `third_party/` — pinned upstream source trees and their own original documentation/licences.

## Reading rules

- “Implemented in source” is not the same as tested, device-accepted, production-enabled or legally cleared.
- A checksum proves byte identity, not redistribution rights.
- A model card or runtime library licence does not automatically license model weights, voices, datasets or sidecars.
- The release workflow and exact packaged artifact determine what is shipped.
- Historical upstream documentation inside vendored source trees is retained as upstream material; it is not a current Director X product specification.
