# Director X documentation

This directory contains the current engineering status, essential operational guides and protected compliance/provenance records. The current project truth is maintained in [CURRENT_STATUS.md](CURRENT_STATUS.md). Read the mandatory [agent and contributor rules](../agents.md) before making changes.

## Current source of truth

- [Current status and action register](CURRENT_STATUS.md) — audited source baseline, CI evidence, release decision, open engineering work and acceptance gates.

## Essential operational guides

- [Firebase backend setup](FIREBASE_BACKEND_SETUP.md)
- [Google Play Billing implementation](GOOGLE_PLAY_BILLING_IMPLEMENTATION.md)
- [Google Play release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [Production AAB release guide](PLAY_STORE_AAB_RELEASE.md)
- [Secret-code administration guide](SECRET_CODE_ADMIN_GUIDE.md)
- [AI model notices](AI_MODEL_NOTICES.md)
- [Model catalogue](models.md)

## Protected records — preserve at their existing paths

- [Licensing status](LICENSING_STATUS.md), model notices/catalogue and root legal notices.
- [Android upload-signing key/certificate record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md).
- [Privacy policy](privacy-policy.md) and [Play Data Safety worksheet](play-data-safety.md).
- Security policies/configuration/tests and all certificate, key and signing records.
- [FFmpeg native promotion/provenance guide](ffmpeg-native-promotion.md) and all FFmpeg native artifacts, scripts, workflows and engine integration.

These protected files are not part of ordinary documentation cleanup. Do not edit, rename, move, delete, regenerate or reformat them without separate exact-path authorization.

## Documentation policy

Keep one current status source. Do not create parallel dated status reports, duplicate plans or stage-completion narratives. Update CURRENT_STATUS.md only after checking the exact Alpha source SHA, relevant tests and current Actions evidence. Historical reports and superseded planning documents have been removed from the active documentation tree; Git history remains the audit trail. Never rewrite an old result as a new verification.
