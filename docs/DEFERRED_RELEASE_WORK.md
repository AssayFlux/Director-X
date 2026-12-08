# Deferred Release Work: Google Play, Billing, Security and Privacy

**Status:** Deferred by product-owner direction on 8 December 2026  
**Branch:** Alpha  
**Scope:** First-version engineering work may proceed without implementing the items in this document. This is a deferral record, not a claim that these release obligations are complete.

## Decision

The current development phase will focus on completing and validating Director X's editing, AI, audio, project, export, UI and first-version product functionality.

The following workstreams are intentionally out of scope for this phase:

1. Google Play Console account setup and release-track administration.
2. Google Play Billing, purchase verification and paid entitlement lifecycle.
3. Security hardening and security acceptance work beyond preserving existing safeguards and CI checks.
4. Privacy engineering, final policy review, network-behaviour verification and Play Data Safety submission.

No production release, paid-access claim, or Play Console submission should be treated as approved by this deferral.

## 1. Google Play Console and distribution

Deferred tasks:
- Confirm application ownership, developer-account verification and account type.
- Confirm package identity and existing application/release history.
- Confirm Play App Signing status, app-signing certificate and upload certificate.
- Confirm the highest version code already used on any Play track.
- Complete store listing, screenshots, content rating, target audience, app access and required declarations.
- Complete internal/closed testing requirements and production rollout planning.
- Build and verify the final signed AAB against the Play release configuration.

Acceptance evidence required later:
- Play Console application and track state reviewed by the owner.
- Version code is strictly monotonic for the existing package.
- Signing certificate and upload identity match the approved Play configuration.
- Play's pre-launch and policy checks are resolved.
- Candidate AAB checksum, build commit and release notes are recorded.

## 2. Billing and paid entitlements

Current source state:
- Tier policy types and feature mappings exist in the application.
- Export tier limits and AI-tool entitlement policy exist.
- The entitlement store is an in-memory, fail-closed projection.
- A verified purchase source, Play Billing client lifecycle and production purchase verifier are not integrated.
- A process restart returns the entitlement projection to Free until a verified snapshot is published.

Deferred tasks:
- Define Plus and Pro product IDs, subscriptions/base plans and any lifetime-purchase requirements.
- Integrate the supported Play Billing library and purchase acknowledgement flow.
- Verify purchase tokens and product-to-tier mappings using an approved trusted verification design.
- Handle pending, active, grace-period, canceled, expired, revoked, refunded and chargeback states.
- Implement restore/re-query, account/device change behaviour and offline entitlement policy.
- Test duplicate events, replay, stale cache, process death and network failure.
- Ensure every premium execution path checks the same authoritative entitlement decision.

Until this work is completed:
- Do not describe Plus or Pro as purchasable or as activated by a real payment.
- Do not add fake purchase buttons or hard-coded production unlocks.
- Keep default behaviour fail-closed as Free.
- Tier policies may be used for development and QA validation only; QA grants are not proof of production purchase enforcement.

Acceptance evidence required later:
- End-to-end Play test purchases and restore tests.
- Verified entitlement lifecycle tests, including revocation and process restart.
- Cross-path enforcement tests for UI actions, direct engine calls, imported projects, preview, export and background work.
- No production bypass or client-trusted purchase grant path.

## 3. Security work

Deferred tasks:
- Complete the release threat model and attack-surface review.
- Verify production signing-key provenance, custody, backup and recovery.
- Review exported/imported project and media formats with adversarial fixtures.
- Reconcile permissions, exported components, deep links, file-provider paths and release merged manifest.
- Review network endpoints, TLS/redirect handling, logging and diagnostic bundles.
- Complete dependency, native-binary, SBOM, provenance and advisory review for the exact release artifact.
- Review branch/repository access controls and release workflow permissions.

Important boundary:
- Existing security controls, source checks, dependency pins, checksum verification and CI gates must remain in place during feature development.
- Deferring additional security work is not permission to weaken, bypass or delete security tests.
- This document is not a security certification.

Acceptance evidence required later:
- Reviewed threat model and remediation record.
- Release artifact and dependency/native provenance reports.
- Signing identity and custody evidence retained privately.
- Adversarial import, storage and intent-boundary tests passing on supported Android versions.

## 4. Privacy and Data Safety work

Deferred tasks:
- Reconcile source-visible data handling with the exact release merged manifest and resolved SDK inventory.
- Perform device network capture for clean install, normal editing, model download, diagnostics and optional network features.
- Verify retention, deletion, opt-in and opt-out behaviour for each data category.
- Complete final privacy-policy and in-app disclosure review.
- Complete the Google Play Data Safety declaration and any SDK/provider disclosures.
- Review analytics, crash reporting, MediaPipe metrics, diagnostics and model/provider network traffic.

Important boundary:
- Do not claim that privacy verification or Play Data Safety submission is complete.
- Preserve current privacy controls and disclosures while this work is deferred.
- The existing engineering worksheet is not a submitted Play declaration.

Acceptance evidence required later:
- Release merged-manifest and SDK inventory.
- Dated network-capture report with destinations and data categories.
- Verified consent, opt-out, deletion and retention tests.
- Owner-approved policy text and completed Play Console declarations.

## 5. Re-entry checklist

Before preparing a public Play release, reopen all four workstreams and update this document with:
- Owner and target date.
- Current source commit and release candidate.
- Required decisions and dependencies.
- Test procedure and acceptance evidence.
- Completion date and reviewer.

## Development boundary for this phase

The active first-version work remains on **Alpha**. The separate `beta` branch is not part of this work and must not be changed.

The active engineering work may improve editing, rendering, AI/model lifecycle, TTS, project compatibility, accessibility, reliability, documentation and automated tests. It must not imply that deferred Play, billing, security or privacy acceptance has been satisfied.
