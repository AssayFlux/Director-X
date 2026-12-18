# Director X documentation

This index separates current engineering truth from historical evidence and owner-controlled release records. **Read [the repository rules](../agents.md) before editing anything.**

## Current Alpha baseline

Start with these files, in this order:

1. [Current project baseline](CURRENT_PROJECT_BASELINE.md) — verified repository/branch baseline and preservation boundaries.
2. [Engineering status](ENGINEERING_STATUS.md) — current Alpha status and verification limits.
3. [Repository audit — 18 December 2026](REPOSITORY_AUDIT_2026-12-18.md) — source, workflow and CI evidence for the current baseline.
4. [Audit issue register](AUDIT_ISSUE_REGISTER.md) — findings and closure evidence.
5. [Implementation master plan](IMPLEMENTATION_MASTER_PLAN.md) — ordered implementation and acceptance work.
6. [Deferred release work](DEFERRED_RELEASE_WORK.md) — external/owner-controlled release gates.

The current release decision remains **NO-GO** until the exact candidate SHA passes required CI/device acceptance and all owner-controlled release gates are evidenced.

## Product and engineering delivery records

- [Stage 1 — Core reliability](STAGE_1_CORE_RELIABILITY_COMPLETION.md) — historical stage record; do not treat its old branch/SHA/status statements as current.
- [Stage 2 — AI engine integration](STAGE_2_AI_ENGINE_INTEGRATION.md)
- [Stage 3 — Partly implemented capabilities](STAGE_3_PARTLY_IMPLEMENTED_COMPLETION.md)
- [Stage 4 — Professional editing](STAGE_4_PROFESSIONAL_EDITING_COMPLETION.md)
- [Stage 5 — Billing and security](STAGE_5_BILLING_SECURITY_COMPLETION.md)
- [Stage 6 — Release readiness](STAGE_6_RELEASE_READINESS_COMPLETION.md)
- [Stage 7 — Editor reliability](STAGE_7_EDITOR_RELIABILITY_COMPLETION.md)

Stage reports document scope and historical integration evidence; a merged PR is not proof of end-to-end acceptance.

## Operational guides and references

- [Firebase backend setup](FIREBASE_BACKEND_SETUP.md)
- [Google Play Billing implementation](GOOGLE_PLAY_BILLING_IMPLEMENTATION.md)
- [Google Play release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [Production AAB release guide](PLAY_STORE_AAB_RELEASE.md)
- [Upstream/native CI baseline](UPSTREAM_CLEARCUT_CI_BASELINE.md)
- [AI model notices](AI_MODEL_NOTICES.md)
- [Model catalogue](models.md)
- [Secret-code admin guide](SECRET_CODE_ADMIN_GUIDE.md)

## Historical evidence

Historical records remain at their established paths because other documents, public links and repository checks refer to them. They are not live status:

- [12 December release-readiness audit](RELEASE_READINESS_AUDIT_2026-12-12.md)
- [13 December release-readiness report](RELEASE_READINESS_2026-12-13.md)
- [16 December repository audit](REPOSITORY_AUDIT_2026-12-16.md)
- [16 December Beta completion snapshot](BETA_COMPLETION_STATUS_2026-12-16.md)

See [Historical records index](history/README.md) for the rules governing archived evidence.

## Protected records — do not modify in general documentation work

The following records remain at their existing paths and are excluded from cleanup, moves, renames and formatting passes:

- Legal/licensing: [LICENSING_STATUS.md](LICENSING_STATUS.md), [AI_MODEL_NOTICES.md](AI_MODEL_NOTICES.md), [models.md](models.md), and root legal notices.
- Privacy and data safety: [privacy policy](privacy-policy.md) and [Play Data Safety worksheet](play-data-safety.md).
- Signing/certificate: [Android upload-signing key record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md) and signing identity records.
- Security and native provenance: security policy/configuration/tests and [FFmpeg native promotion record](ffmpeg-native-promotion.md).

Do not edit, rename, move, delete, regenerate or reformat these without separate, exact-path authorization. See [mandatory preservation rules](../agents.md#2-mandatory-preservation-rules).

## Path and cleanup policy

Existing root-level document paths are intentionally retained for compatibility with inbound Markdown links, public GitHub URLs and tracked-file contracts. This index supplies logical grouping without silently breaking those references. New documents should be placed in the appropriate subdirectory only when doing so does not alter a public/release contract. Do not create duplicate copies of a document merely to make the tree look tidy.
