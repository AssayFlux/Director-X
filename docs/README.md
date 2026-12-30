# Director X documentation

This directory contains the maintained first-party documentation set for Director X Alpha.

## Start here

1. [Product, features and workflows](USER_FEATURES_AND_WORKFLOWS.md)
2. [System architecture](SYSTEM_ARCHITECTURE.md)
3. [SABNAM AI editing](SABNAM_AI_EDITING.md)
4. [Models, media assets and packaging](MEDIA_MODELS_AND_ASSETS.md)
5. [Model registry and activation evidence](models.md)
6. [Artifact-level model rights register](MODEL_ASSET_RIGHTS_REGISTER.md)
7. [Model payload provenance and intake records](../Models/MODEL_PROVENANCE_AND_INTAKE.md)
8. [Licensing, attribution and notices](LICENSING_ATTRIBUTION_AND_NOTICES.md)
9. [Security, privacy and data handling](SECURITY_PRIVACY_AND_DATA.md)
10. [Privacy notice draft](privacy-policy.md)
11. [Google Play Data Safety worksheet](play-data-safety.md)
12. [Billing and backend operations](BILLING_AND_BACKEND.md)
13. [Build, tests, CI and release](BUILD_TEST_AND_RELEASE.md)
14. [Engineering operations](ENGINEERING_OPERATIONS.md)

## Retained roadmap

- [Alpha Upgradation Plan](ALPHA_UPGRADATION_PLAN.md) — retained at the owner's request. It is a planning artifact, not a current status certificate; use the current branch and workflow evidence for live status.

## Authoritative repository records

- `version.properties` — Android version name and code.
- `RELEASE_LEGAL_APPROVAL.json` — machine-readable, fail-closed production release approval record. Its current status is blocked.
- `Licences/`, `Notices/`, `Acknowledgements/` — retained legal texts, notices and attribution records.
- `Models/` — model catalogue, payload provenance and checksum records.
- `third_party/` — pinned upstream source trees and their original documentation/licences.

## Reading rules

- Implemented in source is not the same as tested, device-accepted, production-enabled or legally cleared.
- A checksum proves byte identity, not redistribution rights.
- A model card or runtime library licence does not automatically license model weights, voices, datasets or sidecars.
- The release workflow and exact packaged artifact determine what is shipped.
- Historical upstream documentation inside vendored source trees is retained as upstream material, not as a current Director X product specification.
