# Security, privacy and data handling

**Status:** engineering guidance and source-level controls; not a security certification, penetration-test report or final privacy policy.

## 1. Data-minimization principles

Process user media locally where the implemented workflow supports it. Access only media selected or authorized by the user. Keep temporary media and model data in app-private storage where applicable. Do not collect media content for diagnostics by default. Keep telemetry bounded and avoid sensitive content. Explain permissions and network-dependent features before use. Do not claim the entire application is offline if a configured service, billing or Firebase workflow requires a network.

## 2. Security boundaries

Treat imported media, metadata, model output, interchange files and worker inputs as untrusted. Validate paths, file types, dimensions, duration, sizes and parser limits. Use typed argument arrays and explicit executable allowlists for host processes; never concatenate untrusted shell commands. Restrict filesystem access to approved roots and use private staging. Bound memory, CPU, concurrency, temporary storage, output and job duration. Propagate cancellation and terminate child work safely. Avoid logging secrets, access tokens, private paths or user media content. Verify model hashes before inference and reject invalid payloads. Use revision checks and atomic project transactions to prevent stale or partial edits.

## 3. Android and backend configuration

Release configuration may depend on Firebase and Google Play services. Keep API secrets and private signing material out of source control. Public Firebase client configuration is not equivalent to a private service credential, but it still requires appropriate API restrictions, security rules and backend authorization.

Secret-code administration, purchase verification, entitlements and notifications must be enforced by deployed backend authorization, not client UI state. Source code alone does not prove Firebase rules, IAM roles, Play Console products, RTDN or backend functions are deployed correctly.

## 4. Privacy policy and Data Safety

Consumer-facing privacy policy and Google Play Data Safety declarations must be based on the actual release build and deployed services. Verify data collected, processed, stored and shared by the app and SDKs; purpose, retention, deletion and user controls; media access and whether media leaves the device; crash/diagnostic and analytics behavior; authentication, billing and entitlement flows; Firebase and third-party configuration; encryption in transit/at rest where applicable; and account deletion/support processes where required.

Do not publish a draft as a verified declaration. Do not claim “no data collected” without checking every SDK and network path in the exact release artifact.

## 5. Known engineering review areas

Continue testing process isolation, CPU/memory/disk quotas, file descriptor limits, race-resistant file handling, inherited descriptors, concurrency admission, parser edge cases, cancellation/fault injection and deployed backend rules. Host-only security controls do not automatically protect Android code paths.

## 6. Incident and release discipline

Revoke exposed credentials immediately and rotate affected secrets. Preserve relevant logs without copying user media or secrets into issue reports. Record affected versions, scope, mitigation and follow-up. Run dependency and asset review on each release candidate. Keep production release approval blocked until security and privacy reviewers have verified the exact candidate.
