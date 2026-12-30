# Director X documentation — Alpha

**Current source of truth:** branch `Alpha`. The current audited commit and verification run are recorded in [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md); do not rely on a stale SHA copied into this index.

## Current repository and release records

- [Alpha repository audit](REPOSITORY_AUDIT_ALPHA.md) — repository, licensing, model, in-app notice, security and verification snapshot.
- [Alpha upgrade and completion plan](ALPHA_UPGRADATION_PLAN.md) — detailed checkbox roadmap, source-level findings, CI status, engineering phases, device acceptance and production gates.
- [Licensing and third-party compliance](LICENSING_STATUS.md) — current blockers and required legal evidence.
- [Project licensing decisions](PROJECT_LICENSING_DECISIONS.md) — owner direction, mixed-licensing boundary, monetization and unresolved rights-holder questions.
- [Production release rights gate](PRODUCTION_RELEASE_RIGHTS_GATE.md) — fail-closed owner approval and artifact clearance procedure.
- [Pinned submodule license inventory](../Licences/Upstream/Submodules/README.md) — exact Alpha gitlink SHAs and copied license/notice texts.
- [Resolved dependency inventory](DEPENDENCY_INVENTORY_ALPHA.md) — CI-generated release runtime dependency inventory and scope limits.
- [Model asset rights register](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md) — artifact-level model, tokenizer, voice and sidecar provenance/rights review.
- [Production release rights gate](PRODUCTION_RELEASE_RIGHTS_GATE.md) and [approval record](RELEASE_LEGAL_APPROVAL.json) — fail-closed production packaging gate; currently blocked pending rights-holder/legal evidence.
- [Google Play release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) — current Alpha release decision and evidence gates.
- [SABNAM](SABNAM.md) — product identity and AI editing architecture, phases and acceptance boundaries.
- [Current engineering status](CURRENT_STATUS.md) — implementation and verification status; check the audit SHA before relying on a snapshot.
- [Model catalogue](models.md), [model asset packaging](model-assets-integration.md), and [AI model notices](AI_MODEL_NOTICES.md) — current bundle manifest, provenance and rights boundaries.
- [Security and privacy index](security/README.md), [engine security](security/engine-security.md) and [deployment isolation](security/deployment-isolation.md) — implemented controls, limitations and operator requirements.
- [Privacy policy draft](privacy-policy.md) and [Play Data Safety worksheet](play-data-safety.md) — source-level drafts only; neither is a verified release declaration.
- [Repository workflows](development/repository-workflows.md) — CI workflow responsibilities and verification boundaries.

## Engineering architecture and implementation records

- [Repository integration](architecture/repository-integration.md)
- [MOLI engine orchestration](architecture/engine-orchestration.md)
- [Offline AI editing integration plan](AUTONOMOUS_AI_EDITING_INTEGRATION_PLAN.md)
- [Three-phase AI editing implementation](AI_EDITING_THREE_PHASE_IMPLEMENTATION.md)
- [Phase 2](AI_EDITING_PHASE2.md) and [Phase 3](AI_EDITING_PHASE3.md)
- [Offline model pack](offline-model-pack.md) — target architecture; distinguish from current bundled inventory.
- [FFmpeg native promotion](ffmpeg-native-promotion.md)
- [Firebase backend setup](FIREBASE_BACKEND_SETUP.md)
- [Google Play release checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)

## Historical records

Files with Gamma-era names or dates are historical workstream records, not current Alpha state. Their historical evidence must not be presented as current verification. The latest audit above takes precedence for its stated commit and scope. Keep implementation history where useful, but update current status documents when source state changes.
