# Director X documentation

This documentation describes one Director X application and its internal processing engine.

## Product and release
- [Current integration status](CURRENT_STATUS.md)
- [Gamma integration architecture](GAMMA-INTEGRATION-ARCHITECTURE.md)
- [Android upload signing record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md)
- [Google Play release checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [AAB release procedure](PLAY_STORE_AAB_RELEASE.md)

## Architecture and engine
- [Engine orchestration](architecture/engine-orchestration.md)
- [Repository integration map](architecture/repository-integration.md)
- [Android engine integration boundary](integrations/android-engine.md)
- [Worker backends and capability states](integrations/worker-backends.md)
- [Repository workflows](development/repository-workflows.md)

## Security, privacy and legal
- [Engine security](security/engine-security.md)
- [Deployment isolation](security/deployment-isolation.md)
- [Privacy policy](privacy-policy.md)
- [Play data safety](play-data-safety.md)
- [Licensing status](LICENSING_STATUS.md)
- [Licences](../Licences/README.md)
- [Notices](../Notices/README.md)
- [Acknowledgements](../Acknowledgements/README.md)
- [AI model notices](AI_MODEL_NOTICES.md)

## Memory management and prediction
- [MAAM — Memory Allocation, Assessment & Management](../MAAM/README.md)

## Models
- [Model inventory and policies](models.md)
- [Granite TTM-R2 model and inference contract](../MAAM/models/GraniteTTM/README.md)

Android runtime resources remain in the Android app module. The repository-level `Assets/` directory is the shared source and brand asset library.
