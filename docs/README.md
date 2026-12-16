# Documentation index

**Current source of truth for this task:** [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md). Historical Alpha audit: [Repository audit — 16 December 2026](REPOSITORY_AUDIT_2026-12-16.md).  
**Live engineering summary:** [Engineering status](ENGINEERING_STATUS.md).  
**Release decision:** NO-GO until the current exact-SHA CI and owner-controlled release gates pass.

## Current engineering records

- [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) — live Beta architecture, implementation, CI evidence and remaining acceptance gates.

- [Repository audit](REPOSITORY_AUDIT_2026-12-16.md) — source tree, PR integration, CI logs, feature status and release blockers.
- [Engineering status](ENGINEERING_STATUS.md) — concise live status.
- [Audit issue register](AUDIT_ISSUE_REGISTER.md) — engineering findings and acceptance evidence.
- [Deferred release work](DEFERRED_RELEASE_WORK.md) — owner/deployment gates.
- [Stage 1 — Core reliability](STAGE_1_CORE_RELIABILITY_COMPLETION.md)
- [Stage 2 — AI engine integration](STAGE_2_AI_ENGINE_INTEGRATION.md)
- [Stage 3 — Partly implemented capabilities](STAGE_3_PARTLY_IMPLEMENTED_COMPLETION.md)
- [Stage 4 — Professional editing](STAGE_4_PROFESSIONAL_EDITING_COMPLETION.md)
- [Stage 5 — Billing and security](STAGE_5_BILLING_SECURITY_COMPLETION.md)
- [Stage 6 — Release readiness](STAGE_6_RELEASE_READINESS_COMPLETION.md)
- [Stage 7 — Editor reliability](STAGE_7_EDITOR_RELIABILITY_COMPLETION.md)

## Operational and compliance guides

- [AI model notices](AI_MODEL_NOTICES.md)
- [Model catalogue](models.md)
- [Licensing status](LICENSING_STATUS.md)
- [Firebase backend setup](FIREBASE_BACKEND_SETUP.md)
- [Google Play Billing implementation](GOOGLE_PLAY_BILLING_IMPLEMENTATION.md)
- [Secret-code administrator guide](SECRET_CODE_ADMIN_GUIDE.md)
- [Google Play release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [AAB release guide](PLAY_STORE_AAB_RELEASE.md)
- [Upload-signing-key record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md)
- [Play Data Safety worksheet](play-data-safety.md)
- [Privacy policy draft](privacy-policy.md)
- [Upstream/native CI baseline](UPSTREAM_CLEARCUT_CI_BASELINE.md)

## Manual quality and security audit

- [Manual Deep Code Audit workflow](../.github/workflows/manual-deep-code-audit.yml) — owner-triggered repository-wide source-pattern, secret, static-analysis, dependency/configuration and optional Android lint/JVM test checks. Reports are uploaded as workflow artifacts; findings require human review.

## Historical evidence

- [12 December release-readiness audit](RELEASE_READINESS_AUDIT_2026-12-12.md) — historical snapshot; not current status.
- [13 December release-readiness report](RELEASE_READINESS_2026-12-13.md) — historical snapshot; not current status.

Historical reports are retained for auditability. Their source SHAs, test outcomes and PR boundaries must not be substituted for the current audit.
