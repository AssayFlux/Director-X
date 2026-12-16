> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

> **Current status — 16 Dec 2026:** Stage 5 source is integrated into Alpha through PRs #50–#51. Firebase deployment, Play Console products/base plans, IAM/App Check/RTDN and full Play license-tester lifecycle acceptance remain outstanding. Source integration does not mean live billing. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Stage 5 — Billing and Security

**Branch:** `stage-5/billing-security`  
**Base:** `stage-4/professional-editing` at `507cfa22bfbb64496f163568db585dccee3bd1cc`  
**Design constraint:** Preserve the existing Director X interface and visual language. This stage makes no redesign.

## Scope

1. Play Billing lifecycle: product discovery, checkout, pending state, server verification, acknowledgement, restore, replacement, cancellation/expiry/revocation and RTDN.
2. Firebase production security: deny-by-default Firestore rules, App Check enforcement, trusted callable functions, least-privilege runtime identity and RTDN delivery.
3. Entitlement enforcement: one verified server-derived tier governs UI actions, AI dispatch, imported project features, preview and export/background execution.
4. Account deletion: remove the Firebase identity and personal account data while retaining only the minimum pseudonymous Play identifiers needed for fraud prevention and customer-initiated subscription restoration.
5. Abuse protection: server-side administrator claims, single-use device-bound secret codes, challenge expiry/consumption, rate limits, replay protection and audit records.

## Implementation hardened on this branch

- Added explicit RTDN payload parsing and package-name validation. Unknown packages and malformed/unsupported notifications are ignored.
- Added pseudonymous voided-token tombstones, including when a void notification arrives before first client verification or after account deletion. Delayed verification/restore cannot resurrect those tokens.
- Added per-customer device-challenge throttling, per-admin code-issuance throttling and TTL cleanup for abuse-rate records.
- Separated voided-purchase RTDN from ordinary subscription refresh. A voided purchase revokes its entitlement immediately, records a terminal voided marker, and a later/delayed subscription notification or restore cannot revive that token.
- Hardened account deletion so codes issued by a deleted administrator are revoked; any grant created from those codes is revoked too. Redeemed grants belonging to the deleted account are removed with its entitlement records. Administrator audit records are retained only with the issuer UID replaced by a one-way SHA-256 pseudonym.
- Extended the export entitlement boundary to inspect imported and nested project data. Persisted color grades require Plus/Pro; clip keyframes, speed curves and effect keyframes require Plus/Pro; background-removal effects require Pro; canonical professional mastering chains require Pro.
- Applied the same professional-audio entitlement check to standard video, mixed-render, audio-only and stem export execution paths.
- Added backend RTDN validation tests and Android project-entitlement regression tests.
- Enabled full CI on pushes to this Stage 5 branch and PRs targeting the Stage 4 predecessor.

## Existing source integration retained

- Play Billing subscription products are allowlisted as `directorx_plus` and `directorx_pro`, with `monthly` and `yearly` base plans.
- Client checkout is not itself an entitlement grant. The server verifies the purchase through Google Play Developer API before persisting the grant and acknowledging it.
- Purchase-token and Play-account ownership are checked transactionally; duplicate/replayed tokens and unrelated account rebinding are rejected.
- The RTDN handler re-fetches authoritative subscription state rather than trusting notification state.
- Firestore client writes to entitlements, purchases, Play-account bindings, secret codes, device challenges, rate limits and audit collections are denied.
- Callable billing and account functions enforce Firebase App Check.
- Secret codes are single-use, P-256 device-bound, challenge-based and rate-limited. Admin operations require an out-of-band custom admin claim.
- Entitlement state is in-memory and fail-closed after process restart until a server refresh succeeds. Export engine checks are also enforced below the UI layer.

## Verification required

### Automated, repository-controlled
- Backend TypeScript compile and Node policy tests (`cd backend/functions && npm ci && npm test`).
- Android JVM tests (`:app:testQaUnitTest`), especially entitlement policy, imported project export checks and Play Billing repository tests.
- API 35 and API 37 instrumentation and the full static/supply-chain workflow.
- Firestore rules emulator tests or equivalent reviewed rule evaluation, plus RTDN function integration tests with Firebase/Google API fakes.
- Full diff and secret/dependency audit on one immutable Stage 5 commit.

### Owner / deployment gates — not claimable from source changes alone
- Select and confirm the production Firebase project; configure Authentication, Firestore, App Check/Play Integrity, Functions region, billing plan and budget.
- Deploy the reviewed Firestore rules, indexes/TTL and Cloud Functions to that project.
- Provision the Cloud Functions runtime service identity with minimum Android Publisher permissions; configure Pub/Sub topic IAM and Play Console RTDN.
- Configure the two subscription products/base plans and the package/signing-certificate restrictions in Play Console.
- Publish the account-deletion URL and enter it in Play Console. Verify that in-app deletion and the public deletion path meet Play policy.
- Run real license-tester lifecycle acceptance: purchase, pending, acknowledgement, renewal, grace, hold, cancellation, replacement/upgrade, deferred downgrade, refund/void, restore, reinstall and account deletion.
- Verify abuse controls against deployed Firebase services, including App Check enforcement, admin claim provisioning, device-key lifecycle, rate-limit behavior and concurrent redemption/replay.
- Capture evidence from the exact release candidate and deployed project; no production credentials, purchase tokens, signing keys or service-account files may enter Git.

## Status

**Stage 5 is in progress until automated CI passes on one exact commit and the owner-controlled Firebase/Play Console deployment and real license-tester acceptance gates are evidenced.** Source code, documentation or a green unit test alone do not mean subscriptions are live or production-ready.

No Alpha branch, Stage 2 branch or Stage 4 branch was modified by this Stage 5 work. This branch remains unmerged.
