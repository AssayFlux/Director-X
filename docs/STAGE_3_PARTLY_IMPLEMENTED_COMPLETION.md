> **Live status — 16 December 2026:** This document preserves its original stage/release evidence and is not a current Beta acceptance report. The active implementation branch is `Beta`; see [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md) and [engineering status](ENGINEERING_STATUS.md) for current work and CI. Alpha remains unchanged by the current task.

> **Current status — 16 Dec 2026:** Stage 3 source integration is present in Alpha through PR #42. This report describes implementation scope, not a claim that every capability has passed end-to-end/device acceptance. Use [current repository audit](REPOSITORY_AUDIT_2026-12-16.md) for the live CI and remaining work.

# Stage 3 — Partly Implemented Capability Completion

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Owner-approved scope:** Complete the README's partly implemented areas: Background Removal entitlement enforcement, Pro purchases and entitlements, OpenTimelineIO interoperability, privacy/Data Safety, and Android release verification.

**Branch:** `stage-3/implementation`  
**Base:** Stage 2 branch `stage-2/ai-engine-integration` (approved predecessor)  
**Design constraint:** Preserve the existing Director X interface and visual language. No redesign is part of this stage.

## Implementation record

### 1. Background Removal entitlement and privacy boundaries

The existing source path includes:
- A dedicated `BACKGROUND_REMOVAL` entitlement, required for the `remove_bg` AI action.
- A recursive persisted-project effect check for enabled `BG_REMOVAL` effects, including nested compound clips, before video export.
- Preview policy that does not execute the paid background-removal effect when it is unavailable.
- Versioned, explicit MediaPipe metrics consent; task construction is denied until consent is observed, and revocation closes live MediaPipe task instances.

Existing tests cover Free/Plus denial, Pro access, disabled effects, nested compound clips, default-denied MediaPipe construction, consent grant, stale consent versions, and revocation.

**Remaining acceptance:** Run the entitlement path against the actual production configuration and device; verify every background-job entry point and imported-project/export path in instrumentation. The code path is not proof of Play subscription deployment or runtime acceptance.

### 2. Play purchases and entitlement lifecycle

The existing implementation includes Play Billing product discovery and checkout, server verification through Google Play Developer API, pending/acknowledgement handling, restore, RTDN re-query, secret-code device proof, account deletion, and Firestore rules that deny client writes to protected billing collections.

Stage 3 hardening:
- Owned-subscription query errors now propagate as failures instead of being converted into an empty purchase list. Checkout and restore must not assume that no subscription exists when Play could not answer.
- Added JVM regression tests for successful queries, service failures, and fallback error messages.

**Remaining acceptance:** Deploy the Firebase rules and Functions to the intended project; configure Play products/base plans, Android Publisher IAM, App Check, Pub/Sub RTDN and account-deletion URL; execute license-tester lifecycle tests for purchase, pending, renewal, grace, hold, cancellation, replacement, refund/revocation, restore, reinstall and deletion. These require owner-controlled Firebase/Play Console access and cannot be asserted from repository source alone.

### 3. OpenTimelineIO interoperability

The Kotlin OTIO adapter supports Timeline/Stack/Track/Clip/Gap/Transition objects, rational timebases, media references, speed effects, text overlays, Director X metadata, and safe import previews. Import is non-mutating until the user accepts a fidelity/media report and the caller commits one canonical project document. The Python verification gate uses the pinned official OpenTimelineIO adapter.

Stage 3 hardening:
- Preserve the exact Director X timeline start metadata on import to avoid accumulating frame-rounding/transition-overlap drift on round trips.
- Interpret Director X tail-transition metadata as a tail transition when importing standard OTIO child sequences without private clip metadata.
- Preserve a final trailing transition rather than silently discarding it.
- Tightened the existing rational-timebase round-trip assertion and added a regression test for a trailing transition without private clip metadata.

**Remaining acceptance:** Run the pinned official adapter against actual exported representative Director X projects (not only synthetic fixtures), then import those projects into a clean app install with media relinking and compare tracks, timing, effects, transitions and overlays. External NLE interoperability must be recorded per application/version; OTIO schema validity alone is not universal compatibility proof.

### 4. Privacy and Data Safety

The source contains a privacy dashboard, user-initiated diagnostic export, versioned MediaPipe metrics consent, privacy policy, and a Play Data Safety engineering worksheet. The worksheet explicitly distinguishes source-level declarations from verified release behavior.

**Remaining acceptance:** Capture network traffic on the exact release candidate with metrics consent off/on, model downloads, diagnostics, normal editing and every enabled provider. Reconcile the release merged manifest, resolved runtime SDK graph, provider contracts and actual traffic with the policy and Play Console Data Safety form. Confirm legal entity/contact and publish the privacy and account-deletion URLs. Do not submit the engineering worksheet as if it were a verified declaration.

### 5. Android release verification

The full Android workflow retains JVM, API 35/36 emulator, API 37 managed-device, static/supply-chain, Firebase backend and QA APK/native-alignment checks. Stage 3 adds push verification for `stage-3/implementation` and permits pull requests targeting the approved Stage 2 predecessor, so this isolated branch can receive the same CI gates without merging into Alpha.

**Remaining acceptance:** Complete the full CI run on the final Stage 3 SHA; resolve all actual failures without weakening tests. A production AAB, signer identity, 16 KB alignment for the exact bundle, install/upgrade verification and Play internal testing require the owner-controlled signing and Play Console workflow. No release approval is implied by QA APK success.

## Completion rule

Stage 3 is not complete until the source changes, focused tests, full CI, representative-project OTIO evidence, Firebase/Play lifecycle evidence, exact-release network audit and release verification are attached to one immutable commit. External deployment and device evidence must be recorded as pending until actually produced. Alpha remains read-only; this branch is not to be merged without explicit owner approval.
