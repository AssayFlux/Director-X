# Security and privacy engineering index — Alpha

This directory records source-level controls and operational requirements. It is not a penetration-test report, a deployment certification, a privacy-policy approval or a claim that the app is safe against every hostile input.

## Current security references

- [Engine security](engine-security.md) — process execution boundaries, executable allowlists, environment minimization, timeout/cancellation, bounded output and private staging.
- [Deployment isolation](deployment-isolation.md) — operator-side isolation guidance and the controls that must be enforced by the actual service/container runtime.
- [Privacy policy draft](../privacy-policy.md) — user-facing data-handling draft; not approved or verified for publication.
- [Play Data Safety worksheet](../play-data-safety.md) — source-level data-category inventory; not a completed Play Console declaration.
- [Alpha repository audit](../REPOSITORY_AUDIT_ALPHA.md) — current audit snapshot and release blockers.

## Implemented source controls recorded in Alpha

The engine documentation describes allowlisted absolute executable paths, no shell interpolation, a minimal child-process environment, bounded captured output, timeout/cancellation handling, process-group termination and private staging. These are source-level controls and must be tested against the actual runtime and platform.

## Remaining security and privacy gates

1. Enforce CPU, memory, disk, file-descriptor and process-count limits at the OS/container boundary; configuration guidance alone is not an active sandbox.
2. Validate hostile media/model inputs under fuzzing, fault injection, cancellation and resource-exhaustion tests.
3. Complete race-resistant file-opening and descriptor-inheritance hardening where documented.
4. Verify deployment isolation on the actual host/container profile, including user namespaces, filesystem mounts, network egress and privilege boundaries.
5. Reconcile the exact signed release's permissions, SDK inventory, Firebase configuration and network captures with the privacy notice and Play Data Safety declaration.
6. Exercise account deletion, subscription restoration and retention behavior against the deployed backend.

Do not describe the application or deployment as security-certified until independent testing and release-specific evidence exist.
