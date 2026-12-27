# Director X documentation

This is the documentation set for the unified Director X Android application and its internal native orchestration engine. AssayFlux MOLI is an internal engine identity, not a separate app or documentation product.

## Start here
- [Current Gamma status](CURRENT_STATUS.md) — verified integration boundaries, known gaps and next gates.
- [Unified architecture](GAMMA-INTEGRATION-ARCHITECTURE.md) — application, engine, worker and upstream integration design.
- [Repository architecture](architecture/repository-integration.md) — canonical source layout.
- [Engine orchestration](architecture/engine-orchestration.md) — job, tool, plan and event contracts.

## Engineering
- [Android engine boundary](integrations/android-engine.md)
- [Worker backend integration](integrations/worker-backends.md)
- [Repository workflows](development/repository-workflows.md)
- [Engine security](security/engine-security.md)
- [Deployment isolation](security/deployment-isolation.md)
- [Direct FFmpeg integration](ffmpeg-native-promotion.md)

## Memory and models
- [MADAM — Memory Allocation, Diagnostics, Automation & Adaptive Management](../MADAM/README.md)
- [Granite TTM-R2 model contract](../MADAM/models/GraniteTTM/README.md)
- [Model inventory and activation policy](models/README.md)

MADAM is the single home for memory telemetry, forecasting, admission/allocation policy, reclamation and memory-platform integration. Do not create a second memory-management implementation or move runtime code without updating all build, package, JNI, test and CI references.

## Product, privacy and release
- [Release versioning](../VERSIONING.md) — canonical app version source and release update procedure.
- [Privacy notice draft](privacy-policy.md)
- [Play Data Safety worksheet](play-data-safety.md)
- [Firebase backend setup](FIREBASE_BACKEND_SETUP.md)
- [Google Play billing implementation](GOOGLE_PLAY_BILLING_IMPLEMENTATION.md)
- [Secret-code administration](SECRET_CODE_ADMIN_GUIDE.md)
- [Google Play release checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [AAB release procedure](PLAY_STORE_AAB_RELEASE.md)
- [Android upload-signing record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md)

## Licensing and attribution
- [Licensing status](LICENSING_STATUS.md)
- [Licence index](../Licences/README.md)
- [Per-tool notices](../Notices/README.md)
- [Per-tool acknowledgements](../Acknowledgements/README.md)
- [AI/model notices](AI_MODEL_NOTICES.md)

## Documentation rules
- Describe implementation as complete only when source, tests and required platform evidence support that claim.
- Label plans, candidates, unavailable workers and unverified release requirements explicitly.
- Preserve upstream technical and legal material; consolidate it by subject/vendor rather than retaining a separate MOLI documentation tree.
- Keep links relative and verify them when moving or renaming documents.
- Record the date, branch and commit for audits that make time-sensitive claims. Historical audit records must remain clearly labelled as historical.
